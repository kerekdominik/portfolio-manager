package com.portfolio.dto;

import com.portfolio.entity.enums.QuantityChangeReason;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.LocalDate;

/**
 * Why a holding is changed to another quantity, or deleted.
 *
 * @param previousQuantity what the user saw, so that a change made elsewhere in the meantime is not taken for part of this one
 * @param date             of the sale; not used for a mistake
 * @param price            of one piece in US dollars; not used for a mistake
 */
public record QuantityChangeDto(
        @NotNull(message = "Say whether the holding was sold or entered by mistake") QuantityChangeReason reason,
        @NotNull(message = "Previous quantity is required") Double previousQuantity,
        @PastOrPresent(message = "Sale date cannot be in the future") LocalDate date,
        @PositiveOrZero(message = "Price cannot be negative")
        @DecimalMax(value = "1e20", inclusive = false, message = "Price is too large") Double price) {

    /** JSON can bring NaN, as text, and infinity, as a number too large for a double. */
    @AssertTrue(message = "Previous quantity is not valid")
    public boolean isPreviousQuantityValid() {
        return previousQuantity == null || (Double.isFinite(previousQuantity) && previousQuantity >= 0);
    }

    @AssertTrue(message = "Sale date is required")
    public boolean isDateGivenForSale() {
        return reason != QuantityChangeReason.SOLD || date != null;
    }

    @AssertTrue(message = "Price is required")
    public boolean isPriceGivenForSale() {
        return reason != QuantityChangeReason.SOLD || price != null;
    }
}
