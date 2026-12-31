package com.portfolio.dto.category;

import com.portfolio.entity.enums.InvestmentAccount;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * A choice for one or more lines of the transactions without a category.
 *
 * @param transactionIds one transaction of each line
 * @param categoryId     needed unless the user decides each time or confirms suggestions
 * @param investedIn     needed for an investing category only
 * @param decideEachTime no category is remembered or filled in. No if left out
 * @param onlyThese      only for these transactions instead of their lines, and nothing is remembered. No if left out
 * @param suggested      each line gets the category that is suggested for it, instead of one for all. No if left out
 */
public record SortOutDto(@NotEmpty(message = "Transactions are required") List<@NotNull(message = "Transactions are required") Long> transactionIds,
                         Long categoryId, InvestmentAccount investedIn, Boolean decideEachTime, Boolean onlyThese, Boolean suggested) {
}
