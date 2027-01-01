package com.portfolio.dto.statement;

import java.util.List;

/**
 * What money received can have been paid back for.
 *
 * @param days   how many before the money was received are searched
 * @param likely those it is an equal share of, the nearest first
 * @param others the newest first
 */
public record PaymentsToChooseDto(int days, List<BillPaymentDto> likely, List<BillPaymentDto> others) {

    /** Spring logs answers at debug level, and nothing from a statement may be logged. */
    @Override
    public String toString() {
        return "PaymentsToChooseDto";
    }
}
