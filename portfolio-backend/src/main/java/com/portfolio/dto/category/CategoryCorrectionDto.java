package com.portfolio.dto.category;

import com.portfolio.entity.enums.InvestmentAccount;
import jakarta.validation.constraints.NotNull;

/**
 * @param all        also for all others of the same shop, partner or kind, past and future. No if left out
 * @param investedIn needed for an investing category only
 */
public record CategoryCorrectionDto(@NotNull(message = "Category is required") Long categoryId, Boolean all, InvestmentAccount investedIn) {
}
