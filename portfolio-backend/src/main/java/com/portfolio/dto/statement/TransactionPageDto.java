package com.portfolio.dto.statement;

import java.util.List;
import java.util.Map;

/**
 * @param more  whether there is another page
 * @param found how many there are on all pages
 * @param suggestedPayments what money received was probably paid back for, by its id and the nearest first
 */
public record TransactionPageDto(List<TransactionDto> transactions, boolean more, int found, Map<Long, List<BillPaymentDto>> suggestedPayments) {

    /** Spring logs answers at debug level, and nothing from a statement may be logged. */
    @Override
    public String toString() {
        return "TransactionPageDto";
    }
}
