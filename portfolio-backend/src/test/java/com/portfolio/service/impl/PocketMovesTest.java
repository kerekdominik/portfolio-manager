package com.portfolio.service.impl;

import com.portfolio.entity.enums.TransactionKind;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PocketMovesTest {

    private static final LocalDateTime EIGHT = LocalDateTime.of(2026, 12, 1, 8, 0);

    private static StatementRow transfer(String product, LocalDateTime startedAt, String amount, String currency) {
        return new StatementRow(TransactionKind.TRANSFER, product, startedAt, startedAt, "Invented", new BigDecimal(amount),
                BigDecimal.ZERO, currency, true, null, null, "Invented", null);
    }

    @Test
    void testFindsBothSides() {
        assertEquals(Set.of(0, 2), PocketMoves.in(List.of(transfer("Current", EIGHT, "-500.00", "HUF"),
                transfer("Current", EIGHT, "-300", "HUF"), transfer("Savings", EIGHT, "500", "HUF"))));
    }

    @Test
    void testNeedsTheSameTimeAndCurrencyAndAPocket() {
        assertEquals(Set.of(), PocketMoves.in(List.of(transfer("Current", EIGHT, "-500", "HUF"),
                transfer("Savings", EIGHT.plusSeconds(1), "500", "HUF"), transfer("Savings", EIGHT, "500", "EUR"),
                transfer("Current", EIGHT, "500", "HUF"))));
    }
}
