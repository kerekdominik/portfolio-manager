package com.portfolio.dto.statement;

/**
 * @param saved how many transactions were added
 * @param named how many saved earlier got the name of their partner
 */
public record SavedStatementDto(int saved, int named) {
}
