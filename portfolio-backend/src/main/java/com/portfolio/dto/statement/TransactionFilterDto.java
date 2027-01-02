package com.portfolio.dto.statement;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Which transactions are listed and in which order. What is null leaves none out.
 *
 * @param withoutCategory only those that need a category, no if left out
 * @param from            the first day
 * @param to              the last day
 * @param category        the id of the category the list shows, which includes its subcategories, or of a subcategory
 * @param smallest        the smallest amount, without its sign and in the currency of the account
 * @param largest         the largest amount, likewise
 * @param excluded        only those the user has excluded, no if left out
 * @param sort            newest first if left out
 */
public record TransactionFilterDto(
        Long account,
        Boolean withoutCategory,
        @DateTimeFormat(iso = ISO.DATE) LocalDate from,
        @DateTimeFormat(iso = ISO.DATE) LocalDate to,
        Long category,
        Direction direction,
        @PositiveOrZero(message = "The amount cannot be negative") @Digits(integer = 15, fraction = 4, message = "The amount is not valid") BigDecimal smallest,
        @PositiveOrZero(message = "The amount cannot be negative") @Digits(integer = 15, fraction = 4, message = "The amount is not valid") BigDecimal largest,
        Boolean excluded,
        Sort sort) {

    public TransactionFilterDto {
        withoutCategory = Objects.requireNonNullElse(withoutCategory, false);
        excluded = Objects.requireNonNullElse(excluded, false);
        sort = Objects.requireNonNullElse(sort, Sort.NEWEST);
    }

    public enum Direction {
        IN, OUT
    }

    public enum Sort {
        NEWEST, OLDEST,
        /** By the amount without its sign, in the main currency. Those without an exchange rate come last. */
        LARGEST, SMALLEST
    }
}
