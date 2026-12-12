package com.payflow.accounts.repository;

import com.payflow.accounts.domain.PaymentDebit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PaymentDebitRepository extends JpaRepository<PaymentDebit, UUID> {
}
