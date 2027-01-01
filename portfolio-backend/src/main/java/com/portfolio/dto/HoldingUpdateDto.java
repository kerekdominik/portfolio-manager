package com.portfolio.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.LocalDate;

/**
 * An edited holding. Which stock or coin it is cannot be changed.
 *
 * @param price           0 is fine: some coins are given away
 * @param change          needed if the quantity is another one than before
 * @param paidFromOutside whether the money came from a bank account that is not in the app, null to leave it as it is
 */
public record HoldingUpdateDto(
        @NotNull(message = "Price is required")
        @PositiveOrZero(message = "Price cannot be negative")
        @DecimalMax(value = "1e20", inclusive = false, message = "Price is too large") Double price,
        @NotNull(message = "Quantity is required")
        @Positive(message = "Quantity must be more than 0")
        @DecimalMax(value = "1e20", inclusive = false, message = "Quantity is too large") Double quantity,
        @PastOrPresent(message = "Purchase date cannot be in the future") LocalDate purchaseDate,
        Long groupId,
        @Valid QuantityChangeDto change,
        Boolean paidFromOutside) {
}
