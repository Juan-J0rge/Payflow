package com.payflow.transactions.service;

import com.payflow.common.error.BusinessRuleException;
import com.payflow.common.events.TransactionType;
import com.payflow.common.web.DateRange;
import com.payflow.common.web.PageResponse;
import com.payflow.common.web.Pagination;
import com.payflow.transactions.domain.Movement;
import com.payflow.transactions.domain.MovementDirection;
import com.payflow.transactions.domain.MovementStatus;
import com.payflow.transactions.repository.MovementRepository;
import com.payflow.transactions.web.dto.MovementResponse;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Histórico com filtros combináveis. {@link Specification} monta o WHERE dinamicamente:
 * cada filtro informado vira um predicado; os ausentes são ignorados.
 */
@Service
public class MovementQueryService {

    private static final Set<String> SORTABLE = Set.of("occurredAt", "amount");

    private final MovementRepository movements;

    public MovementQueryService(MovementRepository movements) {
        this.movements = movements;
    }

    public record Filter(LocalDate from, LocalDate to, String zone, TransactionType type,
                         MovementDirection direction, MovementStatus status, UUID accountId) {
    }

    @Transactional(readOnly = true)
    public PageResponse<MovementResponse> search(UUID userId, Filter filter, int page, int size, String sort) {
        DateRange range = DateRange.resolve(filter.from(), filter.to(), filter.zone());

        // O filtro por usuário é SEMPRE aplicado: ninguém consulta o histórico de outra pessoa.
        Specification<Movement> spec = (root, q, cb) -> cb.equal(root.get("userId"), userId);
        spec = spec.and((root, q, cb) -> cb.greaterThanOrEqualTo(root.get("occurredAt"), range.start()));
        spec = spec.and((root, q, cb) -> cb.lessThan(root.get("occurredAt"), range.end()));
        if (filter.type() != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("type"), filter.type()));
        }
        if (filter.direction() != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("direction"), filter.direction()));
        }
        if (filter.status() != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("status"), filter.status()));
        }
        if (filter.accountId() != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("accountId"), filter.accountId()));
        }

        var pageable = Pagination.of(page, size, parseSort(sort));
        return PageResponse.from(movements.findAll(spec, pageable), MovementResponse::from);
    }

    /** "amount,asc" → Sort. Só aceita campos da lista branca (evita ordenar por colunas arbitrárias). */
    static Sort parseSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "occurredAt");
        }
        String[] parts = sort.split(",");
        String field = parts[0].trim();
        if (!SORTABLE.contains(field)) {
            throw new BusinessRuleException("INVALID_SORT", "Ordenação permitida apenas por: " + SORTABLE);
        }
        Sort.Direction direction = parts.length > 1 && "asc".equals(parts[1].trim().toLowerCase(Locale.ROOT))
                ? Sort.Direction.ASC
                : Sort.Direction.DESC;
        // Desempate estável por id: paginação não repete nem pula linhas com mesmo valor.
        return Sort.by(direction, field).and(Sort.by(Sort.Direction.DESC, "id"));
    }
}
