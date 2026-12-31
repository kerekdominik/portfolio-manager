package com.portfolio.service.impl;

import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.enums.TransactionKind;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BalanceCheckTest {

    private static StatementRow row(int day, String amount, String fee, String balance) {
        LocalDateTime time = LocalDateTime.of(2026, 12, day, 8, 0);
        return new StatementRow(TransactionKind.CARD, "Current", time, time, "Shop", new BigDecimal(amount),
                new BigDecimal(fee), "HUF", true, balance == null ? null : new BigDecimal(balance), null, "Shop", null);
    }

    private static StatementRow pending() {
        return new StatementRow(TransactionKind.CARD, "Current", LocalDateTime.of(2026, 12, 1, 9, 0), null, "Shop",
                new BigDecimal("-7"), BigDecimal.ZERO, "HUF", false, null, null, "Shop", null);
    }

    private static BankTransaction saved(String amount, String fee, String balance) {
        BankTransaction transaction = new BankTransaction();
        transaction.setAmount(new BigDecimal(amount));
        transaction.setFee(new BigDecimal(fee));
        transaction.setBalanceAfter(balance == null ? null : new BigDecimal(balance));
        return transaction;
    }

    @Test
    void eachRowLeadsToTheNext() {
        assertNull(new BalanceCheck(List.of(row(1, "100", "0", "100.00"), pending(), row(2, "-30.5", "1.50", "68"))).brokenAt());
    }

    @Test
    void namesTheFirstRowThatDoesNotFollow() {
        assertEquals(2, new BalanceCheck(List.of(row(1, "100", "0", "100"), pending(), row(2, "-30", "0", "60"),
                row(3, "-10", "0", "50"), row(4, "-10", "0", "30"))).brokenAt());
    }

    @Test
    void aRowWithoutABalanceCannotBeTrusted() {
        assertEquals(1, new BalanceCheck(List.of(row(1, "100", "0", "100"), row(2, "-30", "0", null))).brokenAt());
        assertEquals(0, new BalanceCheck(List.of(row(1, "100", "0", null))).brokenAt());
    }

    @Test
    void acceptsRowsThatFollowInTheOrderTheyWereCompleted() {
        assertNull(new BalanceCheck(List.of(row(3, "-10", "0", "60"), row(1, "100", "0", "100"), row(2, "-30", "0", "70"))).brokenAt());
    }

    @Test
    void nothingCompletedIsNothingToCheck() {
        BalanceCheck check = new BalanceCheck(List.of(pending()));

        assertNull(check.brokenAt());
        assertTrue(check.continues(List.of(saved("1", "0", "1")), List.of()));
    }

    @Test
    void continuesTheSavedRowBeforeOrAfter() {
        BalanceCheck check = new BalanceCheck(List.of(row(1, "-10", "1", "89"), row(2, "-9", "0", "80")));

        assertTrue(check.continues(List.of(), List.of()));
        assertTrue(check.continues(List.of(saved("5", "0", "100.0000")), List.of()));
        assertFalse(check.continues(List.of(saved("5", "0", "90")), List.of()));
        assertTrue(check.continues(List.of(), List.of(saved("-20", "2", "58"))));
        assertFalse(check.continues(List.of(), List.of(saved("-20", "0", "58"))));
        // fills only one end of a gap
        assertTrue(check.continues(List.of(saved("5", "0", "100")), List.of(saved("-20", "0", "58"))));
        assertTrue(check.continues(List.of(saved("5", "0", null)), List.of()));
        // the order of completion need not be the order of the balances
        assertTrue(check.continues(List.of(saved("5", "0", "110"), saved("-10", "0", "100")), List.of()));
    }
}
