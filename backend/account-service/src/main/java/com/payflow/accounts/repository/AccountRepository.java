package com.payflow.accounts.repository;

import com.payflow.accounts.domain.Account;
import com.payflow.accounts.domain.AccountStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    Optional<Account> findByIdAndUserId(UUID id, UUID userId);

    List<Account> findAllByUserIdOrderByCreatedAt(UUID userId);

    long countByUserIdAndStatusNot(UUID userId, AccountStatus status);

    boolean existsByNumber(String number);

    Optional<Account> findByNumber(String number);

    /**
     * Busca só o id (sem carregar a entidade). Usado antes de travar as contas numa transferência:
     * se carregássemos a entidade sem lock, o Hibernate reutilizaria essa cópia possivelmente
     * desatualizada mesmo depois do SELECT ... FOR UPDATE.
     */
    @Query("select a.id from Account a where a.number = :number")
    Optional<UUID> findIdByNumber(@Param("number") String number);

    Page<Account> findAllByStatus(AccountStatus status, Pageable pageable);

    /** {@code SELECT ... FOR UPDATE}: outras transações que tentarem travar a mesma conta esperam. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> lockById(@Param("id") UUID id);

    /**
     * Trava várias contas SEMPRE na mesma ordem (por id). Sem isso, A→B e B→A simultâneas
     * podem travar uma conta cada e esperar pela outra para sempre (deadlock).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id in :ids order by a.id")
    List<Account> lockAllByIdOrdered(@Param("ids") Collection<UUID> ids);
}
