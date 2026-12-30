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
     * Whether the rows fit to what is saved. One end is enough, because rows can be missing at the other. Several
     * neighbours are given, because the last one to be completed need not be the one with the last balance.
     *
     * @param before the last saved transactions before the rows
     * @param after  the first saved transactions after the rows
     */
    boolean continues(List<BankTransaction> before, List<BankTransaction> after) {
        List<BankTransaction> comparableBefore = withBalance(before, first());
        List<BankTransaction> comparableAfter = withBalance(after, last());
        if (comparableBefore.isEmpty() && comparableAfter.isEmpty()) {
            return true;
        }
        return comparableBefore.stream().anyMatch(saved ->
                follows(saved.getBalanceAfter(), first().amount(), first().fee(), first().balance()))
                || comparableAfter.stream().anyMatch(saved ->
                follows(last().balance(), saved.getAmount(), saved.getFee(), saved.getBalanceAfter()));
    }

    /** Nothing can be compared if the row at this end has no balance itself. */
    private static List<BankTransaction> withBalance(List<BankTransaction> neighbours, StatementRow end) {
        if (end == null || end.balance() == null) {
            return List.of();
        }
        return neighbours.stream().filter(saved -> saved.getBalanceAfter() != null).toList();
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
