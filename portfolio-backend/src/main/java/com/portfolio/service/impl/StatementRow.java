package com.portfolio.service.impl;

import com.portfolio.entity.enums.TransactionKind;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * A row of a statement as it is in the file.
 *
 * @param completedAt null for a row that is not completed
 * @param description can hold the name of a person, so it must not be saved unless this is a card payment
 * @param balance     null if the file has none for the row
 */
record StatementRow(TransactionKind kind, String product, LocalDateTime startedAt, LocalDateTime completedAt,
                    String description, BigDecimal amount, BigDecimal fee, String currency, boolean completed,
                    BigDecimal balance) {

    private static final String CURRENT = "Current";

    /** Everything but Current is kept in pockets, which Revolut calls Savings in a statement. */
    boolean inPockets() {
        return !CURRENT.equalsIgnoreCase(product);
    }

    /** Without the content, so that it cannot get into a log. */
    @Override
    public String toString() {
        return "StatementRow";
    }
}
