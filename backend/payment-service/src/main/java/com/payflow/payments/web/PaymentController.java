package com.payflow.payments.web;

import com.payflow.common.security.AuthUser;
import com.payflow.common.web.PageResponse;
import com.payflow.common.web.Pagination;
import com.payflow.payments.domain.PaymentStatus;
import com.payflow.payments.service.PaymentService;
import com.payflow.payments.web.dto.PaymentDtos.CreatePaymentRequest;
import com.payflow.payments.web.dto.PaymentDtos.PaymentDetailResponse;
import com.payflow.payments.web.dto.PaymentDtos.PaymentResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * "confirm" e "cancel" são POST em sub-recursos (comandos com regra de negócio),
 * não um PATCH livre do campo status.
 */
@RestController
@RequestMapping("/api/payments")
@Tag(name = "Pagamentos")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Registrar pagamento (fica PENDING até ser confirmado)")
    public PaymentResponse create(@AuthenticationPrincipal Jwt jwt,
                                  @RequestHeader("Idempotency-Key") @Size(min = 1, max = 64) String idempotencyKey,
                                  @Valid @RequestBody CreatePaymentRequest request) {
        return PaymentResponse.from(paymentService.create(AuthUser.from(jwt), request, idempotencyKey));
    }

    @PostMapping("/{id}/confirm")
    @Operation(summary = "Confirmar: PENDING → PROCESSING (o débito é processado de forma assíncrona)")
    public PaymentResponse confirm(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return PaymentResponse.from(paymentService.confirm(AuthUser.from(jwt), id));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancelar um pagamento PENDING")
    public PaymentResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return PaymentResponse.from(paymentService.cancel(AuthUser.from(jwt), id));
    }

    @GetMapping
    @Operation(summary = "Listar meus pagamentos")
    public PageResponse<PaymentResponse> list(@AuthenticationPrincipal Jwt jwt,
                                              @RequestParam(required = false) PaymentStatus status,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        var pageable = Pagination.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(paymentService.list(AuthUser.from(jwt), status, pageable), PaymentResponse::from);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Detalhe do pagamento com histórico de status")
    public PaymentDetailResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return PaymentDetailResponse.from(paymentService.get(AuthUser.from(jwt), id));
    }
}
