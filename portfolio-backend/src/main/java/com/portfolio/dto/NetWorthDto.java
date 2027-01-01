package com.portfolio.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * What the user has at the bank and in the portfolio at the end of a period, and how much of the change is a gain. Joint
 * accounts are not part of it. All amounts are in the main currency, null if a balance or an exchange rate is not known.
 *
 * @param day                the last one of the period, or today if that is earlier
 * @param total              null also before the first saved day, like the portfolio
 * @param gain               the change in the period without what is newly tracked or was moved out
 * @param marketGainsMissing whether the period starts before the first saved day. The gain is then the change in cash and
 *                           what was invested
 * @param portfolioSince     the first saved day, null if there is none
 * @param newlyTracked       what was owned already when it was added to the app, or came from an account that is not in it
 * @param movedOut           what was sent to accounts of the user that are not in the app
 * @param betweenAccounts    what left accounts in the app but is not on another one yet, less what arrived without having left in
 *                           the period. It is no gain either
 * @param withoutPrice       how many holdings are in no figure, because they never had a price
 * @param oldRateDay         the day of the last known rate if it is too old for the last day, otherwise null
 * @param runway             null without a full month in which money was spent
 * @param months             up to six until the end of the period, the oldest first
 */
public record NetWorthDto(LocalDate day, BigDecimal total, BigDecimal cash, BigDecimal portfolio, BigDecimal gain,
                          boolean marketGainsMissing, LocalDate portfolioSince, BigDecimal newlyTracked, BigDecimal movedOut, BigDecimal betweenAccounts,
                          int withoutPrice, LocalDate oldRateDay, RunwayDto runway, List<MonthWorthDto> months) {

    /**
     * How long the cash lasts.
     *
     * @param months     at the average money out of the full months
     * @param fullMonths how many the average is of, up to six
     */
    public record RunwayDto(BigDecimal months, int fullMonths) {
    }

    /**
     * At the end of the month, or of the period if that is earlier.
     *
     * @param portfolio null also before the first saved day
     * @param complete  whether the statements of all accounts have the whole month
     */
    public record MonthWorthDto(YearMonth month, BigDecimal cash, BigDecimal portfolio, boolean complete) {
    }

    /** Spring logs answers at debug level, and nothing from a statement may be logged. */
    @Override
    public String toString() {
        return "NetWorthDto";
    }
}
