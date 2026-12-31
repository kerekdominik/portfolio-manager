package com.portfolio.dto.category;

import com.portfolio.entity.enums.InvestmentAccount;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** What was there before a choice. Sent back, it undoes the choice. */
public record SortedOutDto(@NotNull(message = "Transactions are required") List<@NotNull @Valid TransactionBeforeDto> transactions,
                           @NotNull(message = "What was remembered is required") List<@NotNull @Valid RememberedBeforeDto> remembered) {

    /** @param categoryId null if it had none. An investing one if it was not said where the money went */
    public record TransactionBeforeDto(@NotNull Long id, Long categoryId) {
    }

    /**
     * What was remembered for the shop, partner or kind of a transaction. Nothing if there is neither a category nor decideEachTime.
     *
     * @param decideEachTime no if left out
     */
    public record RememberedBeforeDto(@NotNull Long transactionId, Long categoryId, InvestmentAccount investedIn, Boolean decideEachTime) {
    }
}
