package com.portfolio.dto.statement;

import java.math.BigDecimal;

/**
 * Where the rows of a statement in one currency belong.
 *
 * @param accountId an account of the user, or null to create one
 * @param newName   the name of the account to create
 * @param joint     whether the account to create is shared with someone else, personal if left out
 * @param balance   at the end of the statement, only for a bank whose statements have no balances
 */
public record AccountChoiceDto(String currency, Long accountId, String newName, Boolean joint, BigDecimal balance) {

    /** Spring logs requests at debug level, and nothing about an account may be logged. */
    @Override
    public String toString() {
        return "AccountChoiceDto";
    }
}
