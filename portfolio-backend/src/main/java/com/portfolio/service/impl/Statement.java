package com.portfolio.service.impl;

import com.portfolio.entity.enums.Bank;

import java.time.LocalDate;
import java.util.List;

/**
 * What is in an uploaded file.
 *
 * @param accountNumber    null if the file does not say which account it is of. It must not be saved
 * @param lastDay          the day the file goes up to, null if the rows have balances
 * @param dayOver          it was exported after that day
 * @param rowsMayBeMissing the file was filtered by more than its dates
 * @param rows             oldest first
 */
record Statement(Bank bank, String accountNumber, LocalDate lastDay, boolean dayOver, boolean rowsMayBeMissing, List<StatementRow> rows) {

    /** @param file a package (Excel) or text (CSV) */
    static Statement read(byte[] file) {
        return ExcelReader.isPackage(file) ? OtpParser.parse(file) : RevolutParser.parse(file);
    }

    static final String UNKNOWN = "This is not a statement from Revolut (CSV) or OTP (Excel)";

    /** Without the content, so that it cannot get into a log. */
    @Override
    public String toString() {
        return "Statement";
    }
}
