package com.portfolio.dto.statement;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** What is in a statement. It holds names and messages that are only shown, never saved. */
public record StatementPreviewDto(List<SectionDto> sections) {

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
     * @param accountId the account they were compared with, null if none was chosen or recognised
     */
    public record SectionDto(String currency, Long accountId, List<PartDto> parts) {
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

    public record RowDto(LocalDate day, String text, BigDecimal amount, BigDecimal fee, RowStatus status) {
    }

    /** Spring logs answers at debug level, and nothing from a statement may be logged. */
    @Override
    public String toString() {
        return "StatementPreviewDto";
    }
}
