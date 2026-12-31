package com.portfolio.dto.category;

import com.portfolio.entity.enums.InvestmentAccount;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * What was there before a choice. Sent back, it undoes the choice.
 *
 * @param transactionIds those that had no category and were given one
 */
public record SortedOutDto(@NotNull(message = "Transactions are required") List<@NotNull Long> transactionIds,
                           @NotNull(message = "What was remembered is required") List<@NotNull @Valid RememberedBeforeDto> remembered) {

    /**
     * What was remembered for the shop, partner or kind of a transaction. Nothing if there is neither a category nor decideEachTime.
     *
     * @param decideEachTime no if left out
     */
    public record RememberedBeforeDto(@NotNull Long transactionId, Long categoryId, InvestmentAccount investedIn, Boolean decideEachTime) {
    }
}
