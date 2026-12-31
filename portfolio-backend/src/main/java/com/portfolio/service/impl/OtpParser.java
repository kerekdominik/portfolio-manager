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
    private static final int ACCOUNT = 0;
    private static final int PARTNER_ACCOUNT = 1;
    private static final int PARTNER_NAME = 2;
    private static final int TYPE = 3;
    private static final int MESSAGE = 4;
    private static final int ID = 6;
    private static final int MADE_AT = 7;
    private static final int BOOKED_ON = 8;
    private static final int AMOUNT_COLUMN = 9;
    private static final int CURRENCY = 10;
    private static final Pattern ACCOUNT_NUMBER = Pattern.compile("\\d{16}|\\d{24}");
    private static final String LAST_DAY = "Lekérdezés vége";
    private static final String EXPORTED = "Lekérdezés időpontja";
    private static final String FILTER = "Szűrési feltétel";
    private static final Pattern DATE_FILTER = Pattern.compile("dátum(tól|ig):\\s*\\d{4}-\\d{2}-\\d{2}", Pattern.CANON_EQ);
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
        if (table.stream().anyMatch(row -> !row.cell(CURRENCY).strip().equals("HUF"))) {
            throw new InvalidStatementException("Only HUF statements of OTP are supported");
        }
        List<String> accounts = table.stream().map(row -> accountNumber(row.cell(ACCOUNT))).distinct().toList();
        if (accounts.size() > 1) {
            throw new InvalidStatementException("The statement has more than one account");
        }
        if (!ACCOUNT_NUMBER.matcher(accounts.get(0)).matches()) {
            throw new InvalidStatementException(Statement.UNKNOWN);
        }
        List<StatementRow> rows = new ArrayList<>(table.stream().map(OtpParser::row).toList());
        // the file has the newest first
        Collections.reverse(rows);
        LocalDate lastDay = day(fromBlock(block, LAST_DAY));
        LocalDate exportedOn = day(fromBlock(block, EXPORTED).split(" ")[0]);
        boolean dayOver = exportedOn.isAfter(lastDay);
        return new Statement(Bank.OTP, accounts.get(0), dayOver ? lastDay : exportedOn, dayOver, filtered(block), rows);
    }

    private static String fromBlock(List<ExcelReader.Row> block, String label) {
        return block.stream().filter(row -> row.cell(0).strip().equals(label)).map(row -> row.cell(1).strip())
                .findFirst().orElse("");
    }

    private static LocalDate day(String text) {
        try {
            return LocalDate.parse(text);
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
            String id = row.cell(ID).strip();
            if (id.isEmpty()) {
                throw new IllegalArgumentException();
            }
            String name = row.cell(PARTNER_NAME).strip();
            TransactionKind kind = kind(row.cell(TYPE).strip());
            String partnerAccount = accountNumber(row.cell(PARTNER_ACCOUNT));
            String partner = partnerAccount.isEmpty() ? name : partnerAccount;
            String description = kind == TransactionKind.CARD ? CARD_NUMBER.matcher(name).replaceAll("").strip() : partner;
            String shown = kind == TransactionKind.CARD ? name
                    : Stream.of(row.cell(TYPE), name, row.cell(MESSAGE)).map(String::strip).filter(text -> !text.isEmpty())
                    .collect(Collectors.joining(" · "));
            return new StatementRow(kind, StatementRow.CURRENT, LocalDateTime.parse(row.cell(MADE_AT).strip(), TIME),
                    LocalDate.parse(row.cell(BOOKED_ON).strip()).atStartOfDay(), description, amount(row.cell(AMOUNT_COLUMN).strip()),
                    BigDecimal.ZERO, "HUF", true, null, id, shown,
                    kind == TransactionKind.TRANSFER ? PartnerName.of(name) : null);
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
