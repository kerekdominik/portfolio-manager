package com.portfolio.dto.statement;

import java.util.List;

/** @param more whether there is another page */
public record TransactionPageDto(List<TransactionDto> transactions, boolean more) {

    /** Spring logs answers at debug level, and nothing from a statement may be logged. */
    @Override
    public String toString() {
        return "TransactionPageDto";
    }
}
