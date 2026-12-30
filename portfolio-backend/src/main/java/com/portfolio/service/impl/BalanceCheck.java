package com.portfolio.service.impl;

import com.portfolio.entity.BankTransaction;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Checks whether the balances in the rows of one account add up: balance = previous balance + amount - fee. */
final class BalanceCheck {

    private final List<StatementRow> rows;
    private final List<StatementRow> completed;
    private final List<StatementRow> breaks;

    BalanceCheck(List<StatementRow> rows) {
        this.rows = rows;
        List<StatementRow> asInFile = rows.stream().filter(StatementRow::completed).toList();
        // a card payment can be completed days later, so the file need not be in the order of the balances
        List<StatementRow> asCompleted = asInFile.stream().sorted(Comparator.comparing(StatementRow::completedAt)).toList();
        List<StatementRow> breaksInFile = breaks(asInFile);
        List<StatementRow> breaksAsCompleted = breaks(asCompleted);
        boolean fileOrder = breaksInFile.size() <= breaksAsCompleted.size();
        this.completed = fileOrder ? asInFile : asCompleted;
        this.breaks = fileOrder ? breaksInFile : breaksAsCompleted;
    }

    /** @return the index of the first row that does not follow from the one before, or null if all do */
    Integer brokenAt() {
        if (breaks.isEmpty()) {
            return null;
        }
        StatementRow broken = breaks.get(0);
        for (int i = 0; i < rows.size(); i++) {
            // identical rows are separate rows
            if (rows.get(i) == broken) {
                return i;
            }
        }
        throw new IllegalStateException("The broken row is not one of the rows");
    }

    StatementRow first() {
        return completed.isEmpty() ? null : completed.get(0);
    }

    StatementRow last() {
        return completed.isEmpty() ? null : completed.get(completed.size() - 1);
    }

    /**
     * Whether the rows fit to what is saved. One end is enough, because rows can be missing at the other.
     *
     * @param before the last saved transaction before the rows, null if there is none
     * @param after  the first saved transaction after the rows, null if there is none
     */
    boolean continues(BankTransaction before, BankTransaction after) {
        boolean canCompareBefore = before != null && before.getBalanceAfter() != null
                && first() != null && first().balance() != null;
        boolean canCompareAfter = after != null && after.getBalanceAfter() != null
                && last() != null && last().balance() != null;
        if (!canCompareBefore && !canCompareAfter) {
            return true;
        }
        return canCompareBefore && follows(before.getBalanceAfter(), first().amount(), first().fee(), first().balance())
                || canCompareAfter && follows(last().balance(), after.getAmount(), after.getFee(), after.getBalanceAfter());
    }

    private static List<StatementRow> breaks(List<StatementRow> rows) {
        List<StatementRow> found = new ArrayList<>();
        BigDecimal previous = null;
        for (StatementRow row : rows) {
            if (row.balance() == null || previous != null && !follows(previous, row.amount(), row.fee(), row.balance())) {
                found.add(row);
            }
            previous = row.balance();
        }
        return found;
    }

    private static boolean follows(BigDecimal previous, BigDecimal amount, BigDecimal fee, BigDecimal balance) {
        return previous.add(amount).subtract(fee).compareTo(balance) == 0;
    }
}
