package com.payflow.accounts.domain;

import com.payflow.common.error.BusinessRuleException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Teste unitário puro: sem Spring, sem banco — roda em milissegundos. */
class AccountTest {

    private Account newAccount() {
        return Account.open(UUID.randomUUID(), "Ana Souza", "0001", "12345678");
    }

    @Test
    void novaContaComecaAtivaComSaldoZero() {
        Account account = newAccount();
        assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(account.getBalance()).isEqualByComparingTo("0.00");
    }

    @Test
    void creditoEDebitoAlteramOSaldo() {
        Account account = newAccount();
        account.credit(new BigDecimal("100.00"));
        account.debit(new BigDecimal("30.50"));
        assertThat(account.getBalance()).isEqualByComparingTo("69.50");
    }

    @Test
    void naoPermiteSaldoNegativo() {
        Account account = newAccount();
        account.credit(new BigDecimal("10.00"));
        assertThatThrownBy(() -> account.debit(new BigDecimal("10.01")))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("code").isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(account.getBalance()).isEqualByComparingTo("10.00");
    }

    @Test
    void rejeitaValorZeroOuNegativo() {
        Account account = newAccount();
        assertThatThrownBy(() -> account.credit(BigDecimal.ZERO)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> account.debit(new BigDecimal("-1"))).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void contaBloqueadaNaoMovimenta() {
        Account account = newAccount();
        account.credit(new BigDecimal("50.00"));
        account.block("Suspeita de fraude");
        assertThatThrownBy(() -> account.debit(BigDecimal.ONE))
                .extracting("code").isEqualTo("ACCOUNT_NOT_ACTIVE");
        assertThatThrownBy(() -> account.credit(BigDecimal.ONE))
                .extracting("code").isEqualTo("ACCOUNT_NOT_ACTIVE");
        account.unblock();
        account.debit(BigDecimal.ONE);
        assertThat(account.getBalance()).isEqualByComparingTo("49.00");
    }

    @Test
    void soEncerraContaComSaldoZero() {
        Account account = newAccount();
        account.credit(BigDecimal.TEN);
        assertThatThrownBy(account::close).extracting("code").isEqualTo("ACCOUNT_HAS_BALANCE");
        account.debit(BigDecimal.TEN);
        account.close();
        assertThat(account.getStatus()).isEqualTo(AccountStatus.CLOSED);
        assertThatThrownBy(() -> account.block("x")).extracting("code").isEqualTo("INVALID_STATUS");
    }
}
