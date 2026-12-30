package com.portfolio.service.impl;

import com.portfolio.entity.enums.Bank;
import com.portfolio.entity.enums.TransactionKind;
import com.portfolio.exception.InvalidStatementException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Reads the Excel file exported from OTP's internet bank. Checked with a real export on 2026-12-30. */
final class OtpParser {

    private static final List<String> HEADER = List.of("Számlaszám", "Ellenoldali számlaszám", "Ellenoldali név",
            "Forgalom típusa", "Közlemény", "Tranzakció kategória", "Banki azonosító", "Tranzakció időpontja",
            "Könyvelés dátuma", "Összeg", "Devizanem");
    private static final String LAST_DAY = "Lekérdezés vége";
    private static final String EXPORTED = "Lekérdezés időpontja";
    private static final String FILTER = "Szűrési feltétel";
    private static final Pattern DATE_FILTER = Pattern.compile("dátum(tól|ig):\\s*\\d{4}-\\d{2}-\\d{2}");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    /** Excel files have numbers as doubles, such as -900.0 or 1.25E7. */
    private static final Pattern AMOUNT = Pattern.compile("-?\\d{1,13}(\\.\\d{1,17})?(E\\d{1,2})?");
    private static final int MOST_DIGITS = 13;
    /** The masked end of a card number, or a whole one. */
    private static final Pattern CARD_NUMBER = Pattern.compile("\\*+\\d{4}\\*?|\\d{12,}");
    private static final String NO_SUBACCOUNT = "00000000";

    private OtpParser() {
    }

    static Statement parse(byte[] file) {
        List<ExcelReader.Row> sheet = ExcelReader.read(file);
        int header = 0;
        while (header < sheet.size() && !sheet.get(header).cells().stream().map(String::strip).toList().equals(HEADER)) {
            header++;
        }
        if (header == sheet.size()) {
            throw new InvalidStatementException(Statement.UNKNOWN);
        }
        List<ExcelReader.Row> block = sheet.subList(0, header);
        List<ExcelReader.Row> table = sheet.subList(header + 1, sheet.size()).stream()
                .filter(row -> row.cells().stream().anyMatch(cell -> !cell.isBlank())).toList();
        if (table.isEmpty()) {
            throw new InvalidStatementException("The statement has no transactions");
        }
        if (table.stream().anyMatch(row -> !row.cell(10).strip().equals("HUF"))) {
            throw new InvalidStatementException("Only HUF statements of OTP are supported");
        }
        List<String> accounts = table.stream().map(row -> accountNumber(row.cell(0))).distinct().toList();
        if (accounts.size() > 1) {
            throw new InvalidStatementException("The statement has more than one account");
        }
        List<StatementRow> rows = new ArrayList<>(table.stream().map(OtpParser::row).toList());
        // the file has the newest first
        Collections.reverse(rows);
        return new Statement(Bank.OTP, accounts.get(0), lastDay(block), filtered(block), rows);
    }

    private static String fromBlock(List<ExcelReader.Row> block, String label) {
        return block.stream().filter(row -> row.cell(0).strip().equals(label)).map(row -> row.cell(1).strip())
                .findFirst().orElse("");
    }

    private static LocalDate lastDay(List<ExcelReader.Row> block) {
        try {
            LocalDate lastDay = LocalDate.parse(fromBlock(block, LAST_DAY));
            LocalDate exported = LocalDateTime.parse(fromBlock(block, EXPORTED), TIME).toLocalDate();
            return lastDay.isAfter(exported) ? exported : lastDay;
        } catch (DateTimeParseException e) {
            throw new InvalidStatementException(Statement.UNKNOWN);
        }
    }

    private static boolean filtered(List<ExcelReader.Row> block) {
        return fromBlock(block, FILTER).lines().map(String::strip)
                .anyMatch(line -> !line.isEmpty() && !DATE_FILTER.matcher(line).matches());
    }

    private static StatementRow row(ExcelReader.Row row) {
        try {
            String id = row.cell(6).strip();
            if (id.isEmpty()) {
                throw new IllegalArgumentException();
            }
            String name = row.cell(2).strip();
            TransactionKind kind = kind(row.cell(3).strip());
            String partnerAccount = accountNumber(row.cell(1));
            String description = kind == TransactionKind.CARD ? CARD_NUMBER.matcher(name).replaceAll("").strip()
                    : partnerAccount.isEmpty() ? name : partnerAccount;
            String shown = kind == TransactionKind.CARD ? name
                    : Stream.of(row.cell(3), name, row.cell(4)).map(String::strip).filter(text -> !text.isEmpty())
                    .collect(Collectors.joining(" · "));
            return new StatementRow(kind, StatementRow.CURRENT, LocalDateTime.parse(row.cell(7).strip(), TIME),
                    LocalDate.parse(row.cell(8).strip()).atStartOfDay(), description, amount(row.cell(9).strip()),
                    BigDecimal.ZERO, "HUF", true, null, id, shown);
        } catch (IllegalArgumentException | DateTimeParseException e) {
            // the cause quotes the file, so it is left out on purpose
            throw new InvalidStatementException("Row " + row.number() + " of the statement cannot be read");
        }
    }

    /** What is not recognised is a transfer, whose text is not saved. */
    private static TransactionKind kind(String type) {
        if (type.equals("VÁSÁRLÁS KÁRTYÁVAL")) {
            return TransactionKind.CARD;
        }
        if (type.contains("DÍJ") || type.contains("KÖLTSÉG")) {
            return TransactionKind.FEE;
        }
        if (type.startsWith("KÉSZPÉNZ")) {
            return TransactionKind.CASH;
        }
        return type.startsWith("KAMAT") ? TransactionKind.INTEREST : TransactionKind.TRANSFER;
    }

    /** The same account can be written with 16 digits or with 24, the last eight being zeros. */
    private static String accountNumber(String text) {
        String digits = text.replaceAll("[\\s-]", "");
        return digits.length() == 24 && digits.endsWith(NO_SUBACCOUNT) ? digits.substring(0, 16) : digits;
    }

    private static BigDecimal amount(String text) {
        if (!AMOUNT.matcher(text).matches()) {
            throw new IllegalArgumentException();
        }
        BigDecimal amount = new BigDecimal(text);
        if (amount.precision() - amount.scale() > MOST_DIGITS) {
            throw new IllegalArgumentException();
        }
        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
