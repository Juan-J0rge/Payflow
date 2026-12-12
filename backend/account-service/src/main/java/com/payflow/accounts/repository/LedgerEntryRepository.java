package com.payflow.accounts.repository;

import com.payflow.accounts.domain.LedgerEntry;
import com.payflow.common.events.EntryDirection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, UUID> {

    /** Extrato: lançamentos da conta no intervalo [from, to), mais recentes primeiro (via Pageable). */
    @EntityGraph(attributePaths = "transaction")
    Page<LedgerEntry> findByAccountIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
            UUID accountId, Instant from, Instant to, Pageable pageable);

    /** Usado nos testes de integridade: saldo == Σ créditos − Σ débitos. */
    @Query("select coalesce(sum(e.amount), cast(0 as BigDecimal)) from LedgerEntry e where e.accountId = :accountId and e.direction = :direction")
    BigDecimal sumByAccountAndDirection(@Param("accountId") UUID accountId, @Param("direction") EntryDirection direction);
}
