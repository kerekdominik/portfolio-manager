package com.portfolio.service.impl;

import com.portfolio.entity.BankTransaction;

import java.math.BigDecimal;
import java.util.List;

/** Finds the balance an account ended with. */
final class LastBalance {

    private LastBalance() {
    }

    /**
     * The newest one has it if it continues from the one before. If not, a transaction may have been completed late, and
     * the last balance is that of the newest one no other continues from.
     *
     * @param newestFirst the last few transactions
     * @return null if there is none
     */
    static BigDecimal of(List<BankTransaction> newestFirst) {
        List<BankTransaction> known = newestFirst.stream().filter(row -> row.getBalanceAfter() != null).toList();
        if (known.isEmpty()) {
            return null;
        }
        BankTransaction newest = known.get(0);
        if (known.size() > 1 && before(newest).compareTo(known.get(1).getBalanceAfter()) == 0) {
            return newest.getBalanceAfter();
        }
        return known.stream()
                .filter(row -> known.stream().noneMatch(next -> next != row && before(next).compareTo(row.getBalanceAfter()) == 0))
                .findFirst().orElse(newest).getBalanceAfter();
    }

    private static BigDecimal before(BankTransaction row) {
        return row.getBalanceAfter().subtract(row.getAmount()).add(row.getFee());
    }
}
