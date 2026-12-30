package com.portfolio.service.impl;

import com.portfolio.entity.enums.TransactionKind;
import com.portfolio.exception.InvalidStatementException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** All statements here are invented. */
class RevolutParserTest {

    private static final String HEADER =
            "Type,Product,Started Date,Completed Date,Description,Amount,Fee,Currency,State,Balance\n";

    private static List<StatementRow> parse(String text) {
        return RevolutParser.parse(text.getBytes(StandardCharsets.UTF_8));
    }

    private static String refusal(String text) {
        return assertThrows(InvalidStatementException.class, () -> parse(text)).getMessage();
    }

    @Test
    void readsARow() {
        StatementRow row = parse(HEADER + "Card Payment,Current,2026-11-30 9:05:01,2026-12-02 08:00:00,"
                + "\"Corner \"\"Best\"\" Shop, Budapest\",-1250.50,10.00,HUF,COMPLETED,98739.50\n").get(0);

        assertEquals(TransactionKind.CARD, row.kind());
        assertEquals("Current", row.product());
        assertEquals(LocalDateTime.of(2026, 11, 30, 9, 5, 1), row.startedAt());
        assertEquals(LocalDateTime.of(2026, 12, 2, 8, 0), row.completedAt());
        assertEquals("Corner \"Best\" Shop, Budapest", row.description());
        assertEquals(new BigDecimal("-1250.50"), row.amount());
        assertEquals(new BigDecimal("10.00"), row.fee());
        assertEquals("HUF", row.currency());
        assertEquals(new BigDecimal("98739.50"), row.balance());
        assertTrue(row.completed());
    }

    @Test
    void readsPendingAndRevertedRowsAsNotCompleted() {
        List<StatementRow> rows = parse(HEADER
                + "Card Payment,Current,2026-12-01 10:00:00,,Shop,-5.00,0.00,EUR,PENDING,\n"
                + "Card Payment,Current,2026-12-01 11:00:00,,Shop,-5.00,0.00,EUR,REVERTED,\n");

        assertFalse(rows.get(0).completed());
        assertFalse(rows.get(1).completed());
    }

    @Test
    void everythingButCardPaymentsAndExchangesIsATransfer() {
        List<StatementRow> rows = parse(HEADER
                + "CARD_PAYMENT,Current,2026-12-01 10:00:00,2026-12-01 10:00:00,a,-5,0,EUR,COMPLETED,1\n"
                + "Exchange,Current,2026-12-01 10:00:00,2026-12-01 10:00:00,b,-5,0,EUR,COMPLETED,1\n"
                + "Transfer,Current,2026-12-01 10:00:00,2026-12-01 10:00:00,c,-5,0,EUR,COMPLETED,1\n"
                + "Something New,Current,2026-12-01 10:00:00,2026-12-01 10:00:00,d,-5,0,EUR,COMPLETED,1\n");

        assertEquals(List.of(TransactionKind.CARD, TransactionKind.EXCHANGE, TransactionKind.TRANSFER, TransactionKind.TRANSFER),
                rows.stream().map(StatementRow::kind).toList());
    }

    @Test
    void acceptsAByteOrderMarkAndWindowsLineEnds() {
        assertEquals(1, parse("\uFEFF" + HEADER.replace("\n", "\r\n")
                + "Transfer,Current,2026-12-01 10:00:00,2026-12-01 10:00:00,c,-5,0,EUR,COMPLETED,1\r\n\r\n").size());
    }

    @Test
    void refusesOtherFiles() {
        String reason = "This is not a Revolut statement. Upload the CSV file exported from Revolut";
        assertEquals(reason, refusal(""));
        assertEquals(reason, refusal("Date,Amount\n2026-12-01,5\n"));
        assertEquals(reason, assertThrows(InvalidStatementException.class,
                () -> RevolutParser.parse(new byte[]{'P', 'K', 3, 4, (byte) 0xff, (byte) 0xfe})).getMessage());
    }

    @Test
    void refusesAStatementWithoutRows() {
        assertEquals("The statement has no transactions", refusal(HEADER));
    }

    @Test
    void namesTheRowItCannotReadButNotItsContent() {
        String good = "Transfer,Current,2026-12-01 10:00:00,2026-12-01 10:00:00,c,-5,0,EUR,COMPLETED,1\n";
        for (String bad : List.of(
                "Transfer,Current,2026-12-01 10:00:00,2026-12-01 10:00:00,Secret,five,0,EUR,COMPLETED,1",
                "Transfer,Current,2026-12-01 10:00:00,2026-12-01 10:00:00,Secret,1E999999999,0,EUR,COMPLETED,1",
                "Transfer,Current,2026-12-01 10:00:00,2026-12-01 10:00:00,Secret,1.23456,0,EUR,COMPLETED,1",
                "Transfer,Current,yesterday,2026-12-01 10:00:00,Secret,5,0,EUR,COMPLETED,1",
                "Transfer,Current,2026-12-01 10:00:00,,Secret,5,0,EUR,COMPLETED,1",
                "Transfer,Current,2026-12-01 10:00:00,2026-12-01 10:00:00,Secret,5,0,euro,COMPLETED,1",
                "Transfer,Current,Secret")) {
            assertEquals("Row 3 of the statement cannot be read", refusal(HEADER + good + bad + "\n"));
        }
    }
}
