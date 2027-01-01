package com.portfolio.dto.statement;

import com.portfolio.entity.enums.TransactionKind;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A payment that money was paid back for, or can be.
 *
 * @param day     the day it was completed
 * @param shop    null for a transfer
 * @param partner the short name of who received a transfer, or the full one of a company. Null if it is not known
 * @param amount  less than zero, in the currency of the money paid back
 */
public record BillPaymentDto(Long transactionId, LocalDate day, TransactionKind kind, String shop, String partner, BigDecimal amount) {

    /** Spring logs answers at debug level, and nothing from a statement may be logged. */
    @Override
    public String toString() {
        return "BillPaymentDto";
    }
}
