package com.payflow.payments.service;

import com.payflow.common.error.BusinessRuleException;
import com.payflow.common.error.NotFoundException;
import com.payflow.common.events.PaymentDebitProcessedEvent;
import com.payflow.common.events.PaymentDebitRequestedEvent;
import com.payflow.common.events.PaymentStatusChangedEvent;
import com.payflow.common.messaging.RabbitTopology;
import com.payflow.common.money.Money;
import com.payflow.common.outbox.OutboxWriter;
import com.payflow.common.security.AuthUser;
import com.payflow.payments.client.AccountClient;
import com.payflow.payments.client.AccountClient.AccountView;
import com.payflow.payments.config.PaymentProperties;
import com.payflow.payments.domain.Payment;
import com.payflow.payments.domain.PaymentStatus;
import com.payflow.payments.repository.PaymentRepository;
import com.payflow.payments.web.dto.PaymentDtos.CreatePaymentRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Casos de uso de pagamento. A saga (ver docs/04) funciona assim:
 * confirmar → PROCESSING + pedido de débito (evento) → account-service debita ou recusa →
 * resultado (evento) → COMPLETED ou FAILED.
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    static final int EXPIRATION_BATCH = 100;

    private final PaymentRepository payments;
    private final AccountClient accountClient;
    private final OutboxWriter outbox;
    private final PaymentProperties properties;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public PaymentService(PaymentRepository payments, AccountClient accountClient, OutboxWriter outbox,
                          PaymentProperties properties, TransactionTemplate transactionTemplate, Clock clock) {
        this.payments = payments;
        this.accountClient = accountClient;
        this.outbox = outbox;
        this.properties = properties;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    /**
     * Sem @Transactional no método: a chamada HTTP ao account-service acontece FORA da transação
     * de banco. Segurar uma conexão do pool enquanto esperamos outro serviço é um anti-padrão
     * (com o account-service lento, o pool esgotaria e o payment-service inteiro pararia).
     */
    public Payment create(AuthUser user, CreatePaymentRequest request, String idempotencyKey) {
        BigDecimal amount = Money.normalize(request.amount());
        Money.requireAtMost(amount, properties.maxAmount());

        Optional<Payment> previous = payments.findByUserIdAndIdempotencyKey(user.id(), idempotencyKey);
        if (previous.isPresent()) {
            return replay(previous.get(), request, amount);
        }

        AccountView account = accountClient.getAccount(request.accountId(), user.token());
        if (!account.isActive()) {
            throw new BusinessRuleException("ACCOUNT_NOT_ACTIVE", "A conta de origem não está ativa.");
        }

        try {
            return transactionTemplate.execute(status -> payments.saveAndFlush(Payment.create(
                    user.id(), account.id(), account.number(), request.beneficiaryName(), request.billCode(),
                    amount, request.description(), idempotencyKey, clock.instant())));
        } catch (DataIntegrityViolationException e) {
            // Corrida: duas requisições com a mesma chave chegaram juntas; a UNIQUE escolheu a vencedora.
            Payment winner = payments.findByUserIdAndIdempotencyKey(user.id(), idempotencyKey).orElseThrow(() -> e);
            return replay(winner, request, amount);
        }
    }

    @Transactional
    public Payment confirm(AuthUser user, UUID paymentId) {
        Payment payment = payments.lockByIdAndUserId(paymentId, user.id()).orElseThrow(PaymentService::notFound);
        payment.transitionTo(PaymentStatus.PROCESSING, "Confirmado pelo usuário", clock.instant());
        outbox.write(RabbitTopology.RK_PAYMENT_DEBIT_REQUESTED, payment.getId(), new PaymentDebitRequestedEvent(
                UUID.randomUUID(), clock.instant(), payment.getId(), payment.getAccountId(), payment.getUserId(),
                payment.getAmount(), payment.getBeneficiaryName(), payment.getDescription()));
        return payment;
    }

    @Transactional
    public Payment cancel(AuthUser user, UUID paymentId) {
        Payment payment = payments.lockByIdAndUserId(paymentId, user.id()).orElseThrow(PaymentService::notFound);
        PaymentStatus from = payment.getStatus();
        payment.cancel("Cancelado pelo usuário", clock.instant());
        publishFinalStatus(payment, from);
        return payment;
    }

    /**
     * Resultado do débito vindo do account-service. Idempotente: se o pagamento já saiu de
     * PROCESSING (mensagem duplicada), apenas ignora.
     */
    @Transactional
    public void handleDebitResult(PaymentDebitProcessedEvent result) {
        Optional<Payment> maybe = payments.lockById(result.paymentId());
        if (maybe.isEmpty()) {
            log.warn("Resultado de débito para pagamento desconhecido {}", result.paymentId());
            return;
        }
        Payment payment = maybe.get();
        if (payment.getStatus() != PaymentStatus.PROCESSING) {
            log.info("Resultado duplicado para o pagamento {} (status atual {}); ignorado.",
                    payment.getId(), payment.getStatus());
            return;
        }
        if (result.success()) {
            payment.complete(result.transactionId(), clock.instant());
        } else {
            payment.fail(result.failureReason() != null ? result.failureReason() : result.failureCode(), clock.instant());
        }
        publishFinalStatus(payment, PaymentStatus.PROCESSING);
    }

    /** Cancela pagamentos PENDING mais antigos que o prazo configurado (RN-21). */
    @Transactional
    public int expirePending() {
        Instant now = clock.instant();
        List<Payment> expired = payments.lockExpiredPending(now.minus(properties.pendingExpiration()), EXPIRATION_BATCH);
        for (Payment payment : expired) {
            payment.cancel("Expirado após " + properties.pendingExpiration().toHours() + "h sem confirmação", now);
            publishFinalStatus(payment, PaymentStatus.PENDING);
        }
        return expired.size();
    }

    @Transactional(readOnly = true)
    public Page<Payment> list(AuthUser user, PaymentStatus status, Pageable pageable) {
        return status == null
                ? payments.findAllByUserId(user.id(), pageable)
                : payments.findAllByUserIdAndStatus(user.id(), status, pageable);
    }

    @Transactional(readOnly = true)
    public Payment get(AuthUser user, UUID paymentId) {
        return payments.findWithHistoryByIdAndUserId(paymentId, user.id()).orElseThrow(PaymentService::notFound);
    }

    private void publishFinalStatus(Payment payment, PaymentStatus from) {
        outbox.write(RabbitTopology.RK_PAYMENT_STATUS_CHANGED, payment.getId(), new PaymentStatusChangedEvent(
                UUID.randomUUID(), clock.instant(), payment.getId(), payment.getUserId(), payment.getAccountId(),
                payment.getAccountNumber(), payment.getAmount(), payment.getBeneficiaryName(),
                from.name(), payment.getStatus().name(), payment.getFailureReason()));
    }

    private static Payment replay(Payment previous, CreatePaymentRequest request, BigDecimal amount) {
        if (!previous.sameRequestAs(request.accountId(), request.billCode(), amount)) {
            throw new BusinessRuleException("IDEMPOTENCY_KEY_REUSED", "Esta Idempotency-Key já foi usada em outra operação.");
        }
        return previous;
    }

    private static NotFoundException notFound() {
        return new NotFoundException("PAYMENT_NOT_FOUND", "Pagamento não encontrado.");
    }
}
