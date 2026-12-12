package com.payflow.accounts.web;

import com.payflow.accounts.domain.AccountStatus;
import com.payflow.accounts.service.AccountService;
import com.payflow.accounts.web.dto.AccountDtos.AdminAccountResponse;
import com.payflow.accounts.web.dto.AccountDtos.ChangeAccountStatusRequest;
import com.payflow.common.web.PageResponse;
import com.payflow.common.web.Pagination;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Rotas /api/admin/** exigem ROLE_ADMIN (regra em ResourceServerSecurityConfig). */
@RestController
@RequestMapping("/api/admin/accounts")
@Tag(name = "Administração de contas")
public class AdminAccountController {

    private final AccountService accountService;

    public AdminAccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping
    @Operation(summary = "Listar todas as contas")
    public PageResponse<AdminAccountResponse> list(@RequestParam(required = false) AccountStatus status,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        var pageable = Pagination.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(accountService.listAll(status, pageable), AdminAccountResponse::from);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Bloquear ou desbloquear uma conta")
    public AdminAccountResponse changeStatus(@PathVariable UUID id, @Valid @RequestBody ChangeAccountStatusRequest request) {
        return AdminAccountResponse.from(accountService.changeStatus(id, request));
    }
}
