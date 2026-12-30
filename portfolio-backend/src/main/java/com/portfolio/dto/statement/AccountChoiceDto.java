package com.portfolio.dto.statement;

/**
 * Where the rows of a statement in one currency belong.
 *
 * @param accountId an account of the user, or null to create one
 * @param newName   the name of the account to create
 * @param joint     whether the account to create is shared with someone else, personal if left out
 */
public record AccountChoiceDto(String currency, Long accountId, String newName, Boolean joint) {
}
