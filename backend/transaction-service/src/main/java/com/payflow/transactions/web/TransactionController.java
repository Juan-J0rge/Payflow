package com.payflow.transactions.web;

import com.payflow.common.events.TransactionType;
import com.payflow.common.web.PageResponse;
import com.payflow.transactions.domain.MovementDirection;
import com.payflow.transactions.domain.MovementStatus;
import com.payflow.transactions.service.DashboardService;
import com.payflow.transactions.service.MovementQueryService;
import com.payflow.transactions.service.MovementQueryService.Filter;
import com.payflow.transactions.web.dto.DashboardSummary;
import com.payflow.transactions.web.dto.MovementResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@Tag(name = "Histórico e dashboard")
public class TransactionController {

    private final MovementQueryService queryService;
    private final DashboardService dashboardService;

    public TransactionController(MovementQueryService queryService, DashboardService dashboardService) {
        this.queryService = queryService;
        this.dashboardService = dashboardService;
    }

    @GetMapping("/api/transactions")
    @Operation(summary = "Histórico de movimentações com filtros, paginação e ordenação")
    public PageResponse<MovementResponse> search(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String zone,
            @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) MovementDirection direction,
            @RequestParam(required = false) MovementStatus status,
            @RequestParam(required = false) UUID accountId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "occurredAt,desc") String sort) {
        Filter filter = new Filter(from, to, zone, type, direction, status, accountId);
        return queryService.search(UUID.fromString(jwt.getSubject()), filter, page, size, sort);
    }

    @GetMapping("/api/dashboard/summary")
    @Operation(summary = "Resumo financeiro do período (com cache Redis)")
    public DashboardSummary summary(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String zone) {
        return dashboardService.summary(UUID.fromString(jwt.getSubject()), from, to, zone);
    }
}
