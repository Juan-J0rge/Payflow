package com.payflow.accounts;

import com.payflow.accounts.config.AccountProperties;
import com.payflow.accounts.domain.Account;
import com.payflow.common.security.AuthUser;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

/** Fábricas de objetos para testes unitários (sem banco, os ids são atribuídos por reflexão). */
public final class TestFixtures {

    private TestFixtures() {
    }

    public static AccountProperties properties() {
        return new AccountProperties("0001", 3, new BigDecimal("5000.00"), new BigDecimal("10000.00"));
    }

    public static AuthUser user(String name) {
        return new AuthUser(UUID.randomUUID(), name.toLowerCase() + "@payflow.test", name, Set.of("USER"), "token");
    }

    public static Account account(AuthUser owner, String number, String balance) {
        Account account = Account.open(owner.id(), owner.name(), "0001", number);
        ReflectionTestUtils.setField(account, "id", UUID.randomUUID());
        if (new BigDecimal(balance).signum() > 0) {
            account.credit(new BigDecimal(balance));
        }
        return account;
    }
}
