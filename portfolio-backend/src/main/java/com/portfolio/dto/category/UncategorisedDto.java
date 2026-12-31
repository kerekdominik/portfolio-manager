package com.portfolio.dto.category;

import com.portfolio.entity.enums.RememberedBy;
import com.portfolio.entity.enums.TransactionKind;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * The transactions without a category by what they have in common, to categorise them together.
 *
 * @param lines  the one with the most transactions first
 * @param others how many are in no line, because the user decides each time or nothing tells which others are the same
 */
public record UncategorisedDto(List<LineDto> lines, int others) {

    /**
     * @param transactionId the newest of its transactions, which stands for the line in a choice
     * @param shop          null for anything but a shop
     * @param partner       the short name, or the full one of a company. Null if it is not known
     * @param kind          of the newest transaction
     * @param lastDay       the day of the newest transaction
     * @param converted     the total in the main currency, null if an exchange rate is missing
     * @param transactions  the newest first
     * @param suggestedCategoryId for a well-known shop, null if there is no suggestion. It counts only once the user confirms it
     */
    public record LineDto(Long transactionId, RememberedBy rememberedBy, String shop, String partner, TransactionKind kind,
                          LocalDate lastDay,
                          List<TotalDto> totals, BigDecimal converted, List<LineTransactionDto> transactions,
                          Long suggestedCategoryId) {
    }

    /** Less than zero if more was paid than received. */
    public record TotalDto(String currency, BigDecimal amount) {
    }

    public record LineTransactionDto(Long id, LocalDate day, LocalDateTime startedAt, BigDecimal amount, BigDecimal fee, String currency,
                                     String accountName, BigDecimal balanceAfter, String pocket) {
    }

    /** Spring logs answers at debug level, and nothing from a statement may be logged. */
    @Override
    public String toString() {
        return "UncategorisedDto";
    }
}
