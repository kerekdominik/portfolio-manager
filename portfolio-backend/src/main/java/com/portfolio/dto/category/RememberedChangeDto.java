package com.portfolio.dto.category;

import com.portfolio.entity.enums.InvestmentAccount;

/**
 * @param categoryId     needed unless the user decides each time
 * @param investedIn     needed for an investing category only
 * @param decideEachTime no if left out
 */
public record RememberedChangeDto(Long categoryId, InvestmentAccount investedIn, Boolean decideEachTime) {
}
