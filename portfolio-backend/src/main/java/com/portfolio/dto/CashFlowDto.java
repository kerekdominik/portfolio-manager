package com.portfolio.dto;

import com.portfolio.entity.enums.MainCurrency;
import com.portfolio.entity.enums.StandardCategory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * What came in, went out, was saved and was invested in a period, without own transfers. It is either of the personal
 * accounts or of the joint ones, never of both.
 *
 * @param currency        the main currency, which all amounts are in
 * @param transactions    how many there are in the period, also those in no figure
 * @param moneyOut        spending less refunds, fees included
 * @param moneyIn         income, and on joint accounts what was paid in
 * @param saved           on joint accounts what stayed there
 * @param savingsRate     the part of the money in that was saved, null without money in and for joint accounts
 * @param invested        less the money taken back. Part of what was saved. For joint accounts it is spending instead
 * @param fees            what the bank took on top of the amounts, also for own transfers
 * @param spending        per whole category, the largest first. With the fees it makes up the money out
 * @param income          per whole category, the largest first. With the contributions it makes up the money in
 * @param withoutCategory how many transactions are in no figure because they have no category
 * @param uncategorisedIn  the money in without a category, which is in no other figure
 * @param uncategorisedOut the money out without a category, fees included
 * @param withoutRate     how many are in no figure because no exchange rate is known for their day
 * @param excluded        how many the user has excluded, so that they are only in the net worth, or in the balance of joint accounts
 * @param oldRateDay      the day of the last known rate if some later amounts had to be converted at it, otherwise null
 * @param accounts        all accounts of the view, also if one was chosen
 * @param incomplete      the months of the period for which the data of an account is missing or ends early
 * @param months          up to six until the end of the period or of the data, the oldest first
 * @param changes         null unless the period is one month of the calendar
 * @param hasJointAccount whether the user has one, so there is a view of it
 * @param contributions   what was paid into the joint accounts, null for personal ones
 * @param balance         what is on the joint accounts, null for personal ones
 * @param netWorth        null for joint accounts, and if one account was chosen
 */
public record CashFlowDto(LocalDate from, LocalDate to, MainCurrency currency, int transactions, BigDecimal moneyIn,
                          BigDecimal moneyOut, BigDecimal saved, BigDecimal savingsRate, BigDecimal invested, BigDecimal fees,
                          List<CategoryAmountDto> spending, List<CategoryAmountDto> income, int withoutCategory, BigDecimal uncategorisedIn,
                          BigDecimal uncategorisedOut, int withoutRate, int excluded, LocalDate oldRateDay,
                          List<AccountDataDto> accounts, List<IncompleteDto> incomplete, List<MonthDto> months,
                          ChangesDto changes, boolean hasJointAccount, ContributionsDto contributions, BalanceDto balance,
                          NetWorthDto netWorth) {

    /**
     * @param name     null for a default category
     * @param standard which default category it is, null for one of the user's own
     * @param fixed    for spending only. It is of the category itself and says nothing of its subcategories
     * @param amount   of the whole category. Negative if more was given back than spent, or than came in
     * @param own      the part of it that is in no subcategory
     * @param subcategories those with transactions in the figures of the period, the largest first
     */
    public record CategoryAmountDto(Long id, String name, StandardCategory standard, boolean fixed, BigDecimal amount, BigDecimal own,
                                    List<SubcategoryAmountDto> subcategories) {
    }

    public record SubcategoryAmountDto(Long id, String name, boolean fixed, BigDecimal amount) {
    }

    /**
     * @param complete whether the statements of the chosen accounts have all of it. One that starts later does not matter
     * @param leftOut  how many transactions are in no figure, because they have no category or exchange rate
     * @param contributions null for personal accounts
     */
    public record MonthDto(YearMonth month, BigDecimal moneyIn, BigDecimal moneyOut, boolean complete, int leftOut,
                           ContributionsDto contributions) {
    }

    /**
     * What was paid into joint accounts.
     *
     * @param byUser   less what went back to them, so it can be negative
     * @param byOthers all others together
     */
    public record ContributionsDto(BigDecimal byUser, BigDecimal byOthers) {
    }

    /** @param amount null if the balance or the exchange rate of one of the accounts is not known */
    public record BalanceDto(BigDecimal amount, List<AccountBalanceDto> accounts) {
    }

    /**
     * The newest balance of an account, pockets included.
     *
     * @param day       the last one of its data, null if it has none
     * @param amount    in the currency of the account, null if it is not known
     * @param converted in the main currency at the rate of that day, null if the amount or the rate is not known
     */
    public record AccountBalanceDto(Long accountId, LocalDate day, BigDecimal amount, BigDecimal converted) {
    }

    /**
     * How the spending of a month differs from the average of the three months before.
     *
     * @param months     those the average is of, without any that is not complete. Can be empty
     * @param leftOut    how many transactions of the month and those compared with are in no figure
     * @param categories whole ones with a difference, the largest first, whether more or less was spent
     */
    public record ChangesDto(List<YearMonth> months, int leftOut, List<CategoryChangeDto> categories) {
    }

    /** @param usual the average of the months before */
    public record CategoryChangeDto(Long id, String name, StandardCategory standard, BigDecimal amount, BigDecimal usual) {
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
