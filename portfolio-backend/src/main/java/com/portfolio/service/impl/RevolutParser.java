package com.portfolio.service.impl;

import com.portfolio.entity.enums.Bank;
import com.portfolio.entity.enums.TransactionKind;
import com.portfolio.exception.InvalidStatementException;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Reads the CSV account statement of Revolut. */
final class RevolutParser {

    private static final List<String> HEADER = List.of("Type", "Product", "Started Date", "Completed Date", "Description",
            "Amount", "Fee", "Currency", "State", "Balance");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd H:mm:ss");
    /** What the database keeps without rounding. */
    private static final Pattern AMOUNT = Pattern.compile("-?\\d{1,15}(\\.\\d{1,4})?");
    private static final Pattern CURRENCY = Pattern.compile("[A-Z]{3}");
    private static final String BYTE_ORDER_MARK = "\uFEFF";

    private RevolutParser() {
    }

    static Statement parse(byte[] file) {
        List<List<String>> records = CsvReader.read(decode(file));
        if (records.isEmpty() || !records.get(0).stream().map(String::strip).toList().equals(HEADER)) {
            throw notRevolut();
        }
        if (records.size() == 1) {
            throw new InvalidStatementException("The statement has no transactions");
        }
        List<StatementRow> rows = new ArrayList<>();
        for (int i = 1; i < records.size(); i++) {
            rows.add(row(records.get(i), i + 1));
        }
        return new Statement(Bank.REVOLUT, null, null, false, false, rows);
    }

    private static String decode(byte[] file) {
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file)).toString();
            return text.startsWith(BYTE_ORDER_MARK) ? text.substring(1) : text;
        } catch (CharacterCodingException e) {
            // not text, so something else than a CSV was uploaded
            throw notRevolut();
        }
    }

    private static InvalidStatementException notRevolut() {
        return new InvalidStatementException(Statement.UNKNOWN);
    }

    private static StatementRow row(List<String> fields, int number) {
        try {
            if (fields.size() != HEADER.size()) {
                throw new IllegalArgumentException();
            }
            boolean completed = "COMPLETED".equalsIgnoreCase(fields.get(8).strip());
            String completedAt = fields.get(3).strip();
            String balance = fields.get(9).strip();
            TransactionKind kind = kind(fields.get(0));
            String description = fields.get(4).strip();
            return new StatementRow(kind, fields.get(1).strip(), time(fields.get(2).strip()),
                    completed ? time(completedAt) : null, description, amount(fields.get(5).strip()),
                    amount(fields.get(6).strip()), currency(fields.get(7).strip()), completed,
                    balance.isEmpty() ? null : amount(balance), null, description,
                    kind == TransactionKind.TRANSFER ? PartnerName.ofRevolut(description) : null);
        } catch (IllegalArgumentException | DateTimeParseException e) {
            // the cause quotes the file, so it is left out on purpose
            throw new InvalidStatementException("Row " + number + " of the statement cannot be read");
        }
    }

    private static TransactionKind kind(String type) {
        return switch (type.strip().toUpperCase().replace('_', ' ')) {
            case "CARD PAYMENT" -> TransactionKind.CARD;
            case "EXCHANGE" -> TransactionKind.EXCHANGE;
            default -> TransactionKind.TRANSFER;
        };
    }

    private static LocalDateTime time(String text) {
        return LocalDateTime.parse(text, TIME);
    }

    private static BigDecimal amount(String text) {
        return new BigDecimal(matching(AMOUNT, text));
    }

    private static String currency(String text) {
        return matching(CURRENCY, text);
    }

    private static String matching(Pattern pattern, String text) {
        if (!pattern.matcher(text).matches()) {
            throw new IllegalArgumentException();
        }
        return text;
    }
}
