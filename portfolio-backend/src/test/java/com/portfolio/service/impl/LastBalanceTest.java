package com.portfolio.service.impl;

import com.portfolio.entity.BankTransaction;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class LastBalanceTest {

    private static BankTransaction row(String amount, String fee, String balance) {
        BankTransaction row = new BankTransaction();
        row.setAmount(new BigDecimal(amount));
        row.setFee(new BigDecimal(fee));
        row.setBalanceAfter(balance == null ? null : new BigDecimal(balance));
        return row;
    }

    @Test
    void isTheBalanceOfTheNewestRow() {
        assertEquals(new BigDecimal("68"), LastBalance.of(List.of(row("-30", "2", "68"), row("100", "0", "100"))));
    }

    @Test
    void isTheEndOfTheChainWhenAnEarlierRowWasCompletedLast() {
        // the card payment left 90, then the transfer 70, but the card payment was completed later
        assertEquals(new BigDecimal("70"), LastBalance.of(List.of(row("-10", "0", "90"), row("-20", "0", "70"))));
    }

    @Test
    void isTheNewestWhenTheBalancesGoRound() {
        assertEquals(new BigDecimal("100"), LastBalance.of(List.of(row("100", "0", "100"), row("-100", "0", "0"))));
    }

    @Test
    void isTheNewestAfterAMissingStatement() {
        assertEquals(new BigDecimal("900"), LastBalance.of(List.of(
                row("-100", "0", "900"), row("100", "0", "1000"), row("500", "0", "500"))));
    }

    @Test
    void isBeforeAllWhatTheOldestRowStartedFrom() {
        assertEquals(new BigDecimal("40"), LastBalance.beforeAll(List.of(row("-30", "2", "68"), row("60", "0", "100"))));
        // the one that was made first was completed later
        assertEquals(new BigDecimal("100"), LastBalance.beforeAll(List.of(row("-10", "0", "90"), row("-20", "0", "70"))));
    }

    @Test
    void isUnknownWithoutBalances() {
        assertNull(LastBalance.beforeAll(List.of()));
        assertNull(LastBalance.of(List.of()));
        assertNull(LastBalance.of(List.of(row("1", "0", null))));
    }
}
