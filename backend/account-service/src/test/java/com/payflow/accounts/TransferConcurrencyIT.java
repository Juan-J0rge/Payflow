package com.payflow.accounts;

import com.payflow.accounts.domain.Account;
import com.payflow.accounts.repository.AccountRepository;
import com.payflow.accounts.repository.LedgerEntryRepository;
import com.payflow.accounts.service.AccountService;
import com.payflow.accounts.service.DepositService;
import com.payflow.accounts.service.TransferService;
import com.payflow.accounts.web.dto.AccountDtos.DepositRequest;
import com.payflow.accounts.web.dto.AccountDtos.TransferRequest;
import com.payflow.common.error.BusinessRuleException;
import com.payflow.common.events.EntryDirection;
import com.payflow.common.security.AuthUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static com.payflow.accounts.TestFixtures.user;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Teste de integração com PostgreSQL REAL (Testcontainers). Aqui o lock pessimista e o rollback
 * acontecem de verdade — algo que mocks não conseguem provar.
 * <p>
 * Requer Docker rodando na máquina. Executar: {@code mvn -pl account-service -am verify}.
 */
@Testcontainers
@SpringBootTest(properties = {
        "payflow.outbox.relay.enabled=false",
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://localhost:65535/jwks"
})
class TransferConcurrencyIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    AccountService accountService;
    @Autowired
    DepositService depositService;
    @Autowired
    TransferService transferService;
    @Autowired
    AccountRepository accountRepository;
    @Autowired
    LedgerEntryRepository ledger;

    private Account openWithBalance(AuthUser owner, String amount) {
        Account account = accountService.open(owner);
        depositService.deposit(owner, account.getId(), new DepositRequest(new BigDecimal(amount), null),
                UUID.randomUUID().toString());
        return account;
    }

    private BigDecimal balanceOf(Account account) {
        return accountRepository.findById(account.getId()).orElseThrow().getBalance();
    }

    /** Invariante do ledger: saldo materializado == Σ créditos − Σ débitos. */
    private void assertLedgerMatchesBalance(Account account) {
        BigDecimal credits = ledger.sumByAccountAndDirection(account.getId(), EntryDirection.CREDIT);
        BigDecimal debits = ledger.sumByAccountAndDirection(account.getId(), EntryDirection.DEBIT);
        assertThat(credits.subtract(debits)).isEqualByComparingTo(balanceOf(account));
    }

    private <T> List<Future<T>> runConcurrently(List<Callable<T>> tasks) throws InterruptedException {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        for (Callable<T> task : tasks) {
            futures.add(pool.submit(() -> {
                start.await();   // todas as threads largam juntas
                return task.call();
            }));
        }
        start.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
        return futures;
    }

    @Test
    void duasOuMaisTransferenciasSimultaneasNaoUsamOMesmoSaldo() throws Exception {
        AuthUser ana = user("Ana");
        AuthUser bruno = user("Bruno");
        Account source = openWithBalance(ana, "100.00");
        Account destination = accountService.open(bruno);

        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            tasks.add(() -> {
                try {
                    transferService.transfer(ana, new TransferRequest(source.getId(), destination.getNumber(),
                            new BigDecimal("80.00"), null), UUID.randomUUID().toString());
                    return true;
                } catch (BusinessRuleException e) {
                    assertThat(e.getCode()).isEqualTo("INSUFFICIENT_FUNDS");
                    return false;
                }
            });
        }

        long succeeded = 0;
        for (Future<Boolean> f : runConcurrently(tasks)) {
            if (f.get()) {
                succeeded++;
            }
        }

        assertThat(succeeded).isEqualTo(1);
        assertThat(balanceOf(source)).isEqualByComparingTo("20.00");
        assertThat(balanceOf(destination)).isEqualByComparingTo("80.00");
        assertLedgerMatchesBalance(source);
        assertLedgerMatchesBalance(destination);
    }

    @Test
    void transferenciasCruzadasNaoCausamDeadlockNemCriamDinheiro() throws Exception {
        AuthUser ana = user("Ana");
        AuthUser bruno = user("Bruno");
        Account a = openWithBalance(ana, "1000.00");
        Account b = openWithBalance(bruno, "1000.00");

        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            boolean aToB = i % 2 == 0;
            tasks.add(() -> {
                if (aToB) {
                    transferService.transfer(ana, new TransferRequest(a.getId(), b.getNumber(), BigDecimal.TEN, null),
                            UUID.randomUUID().toString());
                } else {
                    transferService.transfer(bruno, new TransferRequest(b.getId(), a.getNumber(), BigDecimal.TEN, null),
                            UUID.randomUUID().toString());
                }
                return null;
            });
        }

        for (Future<Void> f : runConcurrently(tasks)) {
            f.get(); // propaga qualquer exceção (ex.: deadlock detectado pelo PostgreSQL)
        }

        // 20 idas e 20 voltas de R$ 10: saldos voltam ao inicial e o total do sistema é preservado.
        assertThat(balanceOf(a)).isEqualByComparingTo("1000.00");
        assertThat(balanceOf(b)).isEqualByComparingTo("1000.00");
        assertLedgerMatchesBalance(a);
        assertLedgerMatchesBalance(b);
    }

    @Test
    void repetirAMesmaRequisicaoNaoDuplicaATransferencia() throws Exception {
        AuthUser ana = user("Ana");
        AuthUser bruno = user("Bruno");
        Account source = openWithBalance(ana, "100.00");
        Account destination = accountService.open(bruno);
        String key = UUID.randomUUID().toString();
        TransferRequest request = new TransferRequest(source.getId(), destination.getNumber(), new BigDecimal("25.00"), null);

        List<Callable<UUID>> tasks = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            tasks.add(() -> transferService.transfer(ana, request, key).transactionId());
        }
        List<UUID> ids = new ArrayList<>();
        for (Future<UUID> f : runConcurrently(tasks)) {
            ids.add(f.get());
        }

        assertThat(ids).containsOnly(ids.get(0));
        assertThat(balanceOf(source)).isEqualByComparingTo("75.00");
        assertThat(balanceOf(destination)).isEqualByComparingTo("25.00");
    }
}
