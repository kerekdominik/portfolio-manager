package com.portfolio.dto.statement;

import com.portfolio.entity.enums.Bank;
import com.portfolio.entity.enums.InvestmentAccount;
import com.portfolio.entity.enums.RememberedBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * What is in a statement. It holds names and messages that are only shown, never saved.
 *
 * @param rowsMayBeMissing the file was filtered by more than its dates
 * @param withoutName      how many transactions saved earlier would get the name of their partner
 */
public record StatementPreviewDto(boolean rowsMayBeMissing, int withoutName, List<SectionDto> sections) {

    public enum RowStatus {
        NEW,
        /** Uploaded before. */
        SAVED,
        /** Not completed, so it is not saved. */
        SKIPPED
    }

    /**
     * The rows of one account.
     *
     * @param accountId       the account they were compared with, null if none was chosen or recognised
     * @param balanceDay      the day whose closing balance the user has to give, null if the statement has balances
     * @param dayOver         the statement was exported after that day, otherwise the balance at the export is meant
     * @param expectedBalance what that balance should be after saving the rows, null if it cannot be known
     */
    public record SectionDto(Bank bank, String currency, Long accountId, LocalDate balanceDay, boolean dayOver, BigDecimal expectedBalance,
                             List<PartDto> parts) {
    }

    /**
     * Rows with a balance of their own.
     *
     * @param product   Current, or Savings for the pockets, as in the statement
     * @param brokenRow the index of the first row whose balance does not follow from the row before, null if all do
     * @param continues false if the balances do not fit to those saved for the account, so it may be the wrong one
     */
    public record PartDto(String product, Integer brokenRow, boolean continues, List<RowDto> rows) {
    }

    /**
     * @param number        its place in the file, to choose a category for it
     * @param startedAt     when it was made, in the time of the bank
     * @param balanceAfter  null for OTP, whose statements have no balances
     * @param categorisable it is new, not a move to or from a pocket and not paired
     * @param paidIn       it is categorisable, but money paid into a joint account, which needs no category
     * @param categoryId    the category remembered for it. Without one, the user has to choose
     * @param same          rows with the same number are of the same shop, partner or kind. Null if it is not known
     * @param investedIn    remembered with an investing category
     * @param pair          the other side of a transfer between the user's accounts, null if none was found
     * @param decideEachTime the user said that its shop or partner gets no category by itself
     * @param suggestedCategoryId for a well-known shop without a remembered category, null if there is no suggestion
     */
    public record RowDto(int number, LocalDate day, LocalDateTime startedAt, String text, BigDecimal amount, BigDecimal fee,
                         BigDecimal balanceAfter, RowStatus status,
                         boolean categorisable, boolean paidIn, Long categoryId, RememberedBy rememberedBy, Integer same,
                         InvestmentAccount investedIn, TransferPairDto pair, boolean decideEachTime, Long suggestedCategoryId) {
    }

    /** Spring logs answers at debug level, and nothing from a statement may be logged. */
    @Override
    public String toString() {
        return "StatementPreviewDto";
    }
}
