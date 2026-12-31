package com.portfolio.dto.category;

import com.portfolio.entity.enums.InvestmentAccount;

/**
 * A category chosen in the preview of a statement.
 *
 * @param row the number of the row, as given in the preview
 * @param all also for all others of the same shop, partner or kind, past and future. No if left out
 * @param investedIn needed for an investing category only
 * @param suggested it was suggested and the user left it, so what they chose or remembered before goes first. Only with all. No if left out
 */
public record RowCategoryDto(Integer row, Long categoryId, Boolean all, InvestmentAccount investedIn, Boolean suggested) {
}
