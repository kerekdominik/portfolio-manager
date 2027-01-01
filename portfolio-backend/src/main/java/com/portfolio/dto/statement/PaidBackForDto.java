package com.portfolio.dto.statement;

import jakarta.validation.constraints.NotNull;

/** @param paymentId the transaction that the money was paid back for */
public record PaidBackForDto(@NotNull(message = "Choose a payment") Long paymentId) {
}
