package com.payflow.accounts.repository;

import com.payflow.accounts.domain.FinancialTransaction;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface FinancialTransactionRepository extends JpaRepository<FinancialTransaction, UUID> {

    @EntityGraph(attributePaths = "entries")
    Optional<FinancialTransaction> findByInitiatedByAndIdempotencyKey(UUID initiatedBy, String idempotencyKey);

    @EntityGraph(attributePaths = "entries")
    Optional<FinancialTransaction> findWithEntriesById(UUID id);
}
