package com.payflow.accounts.web;

import com.payflow.accounts.service.AccountService;
import com.payflow.accounts.service.DepositService;
import com.payflow.accounts.service.StatementService;
import com.payflow.accounts.web.dto.AccountDtos.AccountLookupResponse;
import com.payflow.accounts.web.dto.AccountDtos.AccountResponse;
import com.payflow.accounts.web.dto.AccountDtos.DepositRequest;
import com.payflow.accounts.web.dto.StatementEntryResponse;
import com.payflow.accounts.web.dto.TransactionReceipt;
import com.payflow.common.security.AuthUser;
import com.payflow.common.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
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

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Controller fino: traduz HTTP ↔ DTO e delega. Nenhuma regra de negócio aqui. */
@RestController
@RequestMapping("/api/accounts")
@Tag(name = "Contas")
public class AccountController {

    private final AccountService accountService;
    private final DepositService depositService;
    private final StatementService statementService;

    public AccountController(AccountService accountService, DepositService depositService,
                             StatementService statementService) {
        this.accountService = accountService;
        this.depositService = depositService;
        this.statementService = statementService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Abrir uma nova conta (máximo de 3 por usuário)")
    public AccountResponse open(@AuthenticationPrincipal Jwt jwt) {
        return AccountResponse.from(accountService.open(AuthUser.from(jwt)));
    }

    @GetMapping
    @Operation(summary = "Listar minhas contas")
    public List<AccountResponse> listMine(@AuthenticationPrincipal Jwt jwt) {
        return accountService.listMine(AuthUser.from(jwt)).stream().map(AccountResponse::from).toList();
    }

    @GetMapping("/lookup")
    @Operation(summary = "Consultar uma conta de destino pelo número (nome mascarado)")
    public AccountLookupResponse lookup(@RequestParam @Pattern(regexp = "\\d{8}") String number) {
        return accountService.lookup(number);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Detalhes e saldo de uma conta própria")
    public AccountResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return AccountResponse.from(accountService.getMine(AuthUser.from(jwt), id));
    }

    @PostMapping("/{id}/deposits")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Depósito simulado (exige Idempotency-Key)")
    public TransactionReceipt deposit(@AuthenticationPrincipal Jwt jwt,
                                      @PathVariable UUID id,
                                      @RequestHeader("Idempotency-Key") @Size(min = 1, max = 64) String idempotencyKey,
                                      @Valid @RequestBody DepositRequest request) {
        return depositService.deposit(AuthUser.from(jwt), id, request, idempotencyKey);
    }

    @PostMapping("/{id}/close")
    @Operation(summary = "Encerrar conta própria (saldo deve ser zero)")
    public AccountResponse close(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return AccountResponse.from(accountService.close(AuthUser.from(jwt), id));
    }

    @GetMapping("/{id}/statement")
    @Operation(summary = "Extrato da conta, paginado")
    public PageResponse<StatementEntryResponse> statement(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String zone,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return statementService.statement(AuthUser.from(jwt), id, from, to, zone, page, size);
    }
}
