package com.portfolio.dto;

import com.portfolio.entity.enums.MainCurrency;
import com.portfolio.entity.enums.StandardCategory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * What came in, went out, was saved and was invested in a period, without joint accounts and own transfers.
 *
 * @param currency        the main currency, which all amounts are in
 * @param transactions    how many there are in the period, also those in no figure
 * @param moneyOut        spending less refunds, fees included
 * @param savingsRate     the part of the money in that was saved, null without money in
 * @param invested        less the money taken back. Part of what was saved
 * @param fees            what the bank took on top of the amounts, also for own transfers
 * @param spending        per category, the largest first. With the fees it makes up the money out
 * @param withoutCategory how many transactions are in no figure because they have no category
 * @param uncategorisedIn  the money in without a category, which is in no other figure
 * @param uncategorisedOut the money out without a category, fees included
 * @param withoutRate     how many are in no figure because no exchange rate is known for their day
 * @param oldRateDay      the day of the last known rate if some later amounts had to be converted at it, otherwise null
 * @param accounts        all personal accounts, also if one was chosen
 * @param incomplete      the months of the period for which the data of an account is missing or ends early
 */
public record CashFlowDto(LocalDate from, LocalDate to, MainCurrency currency, int transactions, BigDecimal moneyIn,
                          BigDecimal moneyOut, BigDecimal saved, BigDecimal savingsRate, BigDecimal invested, BigDecimal fees,
                          List<CategorySpendingDto> spending, int withoutCategory, BigDecimal uncategorisedIn,
                          BigDecimal uncategorisedOut, int withoutRate, LocalDate oldRateDay,
                          List<AccountDataDto> accounts, List<IncompleteDto> incomplete) {

    /**
     * @param name     null for a default category
     * @param standard which default category it is, null for one of the user's own
     * @param amount   negative if more was given back than spent
     */
    public record CategorySpendingDto(Long id, String name, StandardCategory standard, BigDecimal amount) {
    }

    /** From when until when an account has data, null if it has none. */
    public record AccountDataDto(Long id, String name, String currency, LocalDate dataFrom, LocalDate dataUntil) {
    }

    public record IncompleteDto(Long accountId, List<YearMonth> months) {
    }

    /** Spring logs answers at debug level, and nothing from a statement may be logged. */
    @Override
    public String toString() {
        return "CashFlowDto";
    }
}
