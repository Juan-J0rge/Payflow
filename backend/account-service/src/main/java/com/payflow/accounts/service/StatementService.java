package com.payflow.accounts.service;

import com.payflow.accounts.repository.AccountRepository;
import com.payflow.accounts.repository.LedgerEntryRepository;
import com.payflow.accounts.web.dto.StatementEntryResponse;
import com.payflow.common.security.AuthUser;
import com.payflow.common.web.DateRange;
import com.payflow.common.web.PageResponse;
import com.payflow.common.web.Pagination;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

/** Extrato oficial da conta, lido direto do ledger (fonte da verdade, consistência forte). */
@Service
public class StatementService {

    private final AccountRepository accounts;
    private final LedgerEntryRepository entries;

    public StatementService(AccountRepository accounts, LedgerEntryRepository entries) {
        this.accounts = accounts;
        this.entries = entries;
    }

    @Transactional(readOnly = true)
    public PageResponse<StatementEntryResponse> statement(AuthUser user, UUID accountId, LocalDate from, LocalDate to,
                                                          String zone, int page, int size) {
        accounts.findByIdAndUserId(accountId, user.id()).orElseThrow(AccountService::accountNotFound);
        DateRange range = DateRange.resolve(from, to, zone);
        var pageable = Pagination.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(
                entries.findByAccountIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                        accountId, range.start(), range.end(), pageable),
                StatementEntryResponse::from);
    }
}
