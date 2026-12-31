package com.portfolio.dto.category;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Lines of the transactions without a category that get the category suggested for them.
 *
 * @param transactionIds one transaction of each line
 */
public record ConfirmedSuggestionsDto(
        @NotEmpty(message = "Transactions are required") List<@NotNull(message = "Transactions are required") Long> transactionIds) {
}
