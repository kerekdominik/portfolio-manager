package com.portfolio.dto;

import com.portfolio.dto.CashFlowDto.CategoryAmountDto;
import com.portfolio.dto.CashFlowDto.SubcategoryAmountDto;
import com.portfolio.dto.statement.TransactionDto;
import com.portfolio.entity.enums.MainCurrency;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * The transactions that make up the figure of a category or a subcategory in the cash flow of a period.
 *
 * @param currency    the main currency, which all amounts but those of the transactions are in
 * @param accountName the account the figures are of, null for all of the view
 * @param category    the whole one with its figure, which is of all payments and not only of those on this page
 * @param subcategory with its figure if the payments are only those of a subcategory, otherwise null. All that follows is then of it alone
 * @param usual       null unless the period is one month of the calendar and there are complete ones to compare it with
 * @param months      up to six until the end of the period or of the data, the oldest first
 * @param incomplete  the months of the period for which the data of an account is missing or ends early
 * @param withoutRate how many payments are not in the figure because no exchange rate is known for their day
 * @param oldRateDay  the day of the last known rate if some later payments had to be converted at it, otherwise null
 * @param payments    a page of them, newest first
 * @param more        whether there is another page
 */
public record CategoryPaymentsDto(LocalDate from, LocalDate to, MainCurrency currency, String accountName, CategoryAmountDto category,
                                  SubcategoryAmountDto subcategory,
                                  UsualDto usual, List<CategoryMonthDto> months, List<IncompleteAccountDto> incomplete, int withoutRate,
                                  LocalDate oldRateDay, List<PaymentDto> payments, boolean more) {

    public record IncompleteAccountDto(String accountName, List<YearMonth> months) {
    }

    /** @param months the complete ones of the three before, which the average amount is of */
    public record UsualDto(List<YearMonth> months, BigDecimal amount) {
    }

    /**
     * @param complete whether the statements of the chosen accounts have all of it. One that starts later does not matter
     * @param leftOut  how many payments are not in the amount, because no exchange rate is known
     */
    public record CategoryMonthDto(YearMonth month, BigDecimal amount, boolean complete, int leftOut) {
    }

    /** @param converted its amount in the main currency, null without an exchange rate */
    public record PaymentDto(TransactionDto transaction, BigDecimal converted) {
        /** Spring logs answers at debug level, and nothing from a statement may be logged. */
        @Override
        public String toString() {
            return "PaymentDto";
        }
    }

    /** Spring logs answers at debug level, and nothing from a statement may be logged. */
    @Override
    public String toString() {
        return "CategoryPaymentsDto";
    }
}
