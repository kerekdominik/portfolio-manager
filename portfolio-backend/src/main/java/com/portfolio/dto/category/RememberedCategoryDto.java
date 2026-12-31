package com.portfolio.dto.category;

import com.portfolio.entity.enums.InvestmentAccount;
import com.portfolio.entity.enums.RememberedBy;
import com.portfolio.entity.enums.TransactionKind;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * The category that is filled in for a shop, a partner or a kind of transaction.
 *
 * @param shop           null for anything but a shop
 * @param partner        the short name, or the full one of a company. Null if it is not known
 * @param kind           null for anything but a kind
 * @param categoryId     null if the user decides each time
 * @param investedIn     for an investing category, null if the user was not asked yet
 * @param transactions   how many transactions there are of it, whatever their category
 * @param lastDay        the day of the newest one. Null, like its amount and currency, if there is none
 */
public record RememberedCategoryDto(Long id, RememberedBy rememberedBy, String shop, String partner, TransactionKind kind, Long categoryId,
                                    InvestmentAccount investedIn, boolean decideEachTime, int transactions,
                                    LocalDate lastDay, BigDecimal lastAmount, String lastCurrency) {

    /** Spring logs answers at debug level, and what a user spends on may not be logged. */
    @Override
    public String toString() {
        return "RememberedCategoryDto";
    }
}
