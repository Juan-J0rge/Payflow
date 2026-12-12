package com.payflow.accounts.web;

import com.payflow.accounts.service.TransferService;
import com.payflow.accounts.web.dto.AccountDtos.TransferRequest;
import com.payflow.accounts.web.dto.TransactionReceipt;
import com.payflow.common.security.AuthUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/transfers")
@Tag(name = "Transferências")
public class TransferController {

    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Transferir entre contas (exige Idempotency-Key)")
    public TransactionReceipt transfer(@AuthenticationPrincipal Jwt jwt,
                                       @RequestHeader("Idempotency-Key") @Size(min = 1, max = 64) String idempotencyKey,
                                       @Valid @RequestBody TransferRequest request) {
        return transferService.transfer(AuthUser.from(jwt), request, idempotencyKey);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Comprovante de uma transferência da qual participei")
    public TransactionReceipt get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return transferService.get(AuthUser.from(jwt), id);
    }
}
