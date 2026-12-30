package com.portfolio.service.impl;

import com.portfolio.entity.BankTransaction;

import java.math.BigDecimal;
import java.util.List;

/** Finds the balance an account ended with. */
final class LastBalance {

    private LastBalance() {
    }

    /**
     * The last transaction to be completed need not have the last balance, so it is the one no other continues from.
     *
     * @param newestFirst the last few transactions
     * @return null if there is none
     */
    static BigDecimal of(List<BankTransaction> newestFirst) {
        List<BankTransaction> known = newestFirst.stream().filter(row -> row.getBalanceAfter() != null).toList();
        return known.stream()
                .filter(row -> known.stream().noneMatch(next -> next != row && before(next).compareTo(row.getBalanceAfter()) == 0))
                .findFirst().or(() -> known.stream().findFirst())
                .map(BankTransaction::getBalanceAfter).orElse(null);
    }

    private static BigDecimal before(BankTransaction row) {
        return row.getBalanceAfter().subtract(row.getAmount()).add(row.getFee());
    }
}
