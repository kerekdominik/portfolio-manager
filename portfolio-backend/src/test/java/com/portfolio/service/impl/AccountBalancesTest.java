package com.portfolio.service.impl;

import com.portfolio.dto.statement.BankAccountDto.DifferenceDto;
import com.portfolio.service.impl.AccountBalances.Confirmed;
import com.portfolio.service.impl.AccountBalances.Movement;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class AccountBalancesTest {

    private static LocalDate december(int day) {
        return LocalDate.of(2026, 12, day);
    }

    private static Confirmed confirmed(int day, long importId, String balance) {
        return new Confirmed(december(day), false, importId, new BigDecimal(balance));
    }

    private static Movement movement(int day, long importId, String change) {
        return new Movement(december(day), importId, new BigDecimal(change));
    }

    @Test
    void testIsUnknownWithoutAConfirmedBalance() {
        AccountBalances balances = new AccountBalances(List.of(), List.of(movement(2, 1, "-900")));

        assertNull(balances.last());
        assertNull(balances.on(december(5)));
    }

    @Test
    void testWorksOutEarlierBalancesFromTheRows() {
        AccountBalances balances = new AccountBalances(List.of(confirmed(10, 1, "5000")),
                List.of(movement(2, 1, "-900"), movement(5, 1, "3000"), movement(10, 1, "-100")));

        assertEquals(new BigDecimal("5000"), balances.on(december(10)));
        assertEquals(new BigDecimal("5100"), balances.on(december(5)));
        assertEquals(new BigDecimal("2100"), balances.on(december(4)));
        assertEquals(new BigDecimal("3000"), balances.on(december(1)));
    }

    @Test
    void testAddsWhatCameLaterAlsoOnTheSameDay() {
        AccountBalances balances = new AccountBalances(List.of(confirmed(10, 1, "5000")),
                List.of(movement(10, 1, "-100"), movement(10, 2, "-40"), movement(12, 2, "-7")));

        assertEquals(new BigDecimal("4960"), balances.on(december(10)));
        assertEquals(new BigDecimal("4953"), balances.last());
    }

    @Test
    void testABalanceOfADayThatWasOverIncludesAllItsRows() {
        Confirmed over = new Confirmed(december(10), true, 1, new BigDecimal("4500"));
        AccountBalances balances = new AccountBalances(List.of(over), List.of(movement(10, 2, "-500"), movement(11, 2, "-7")));

        assertEquals(new BigDecimal("4500"), balances.on(december(10)));
        assertEquals(new BigDecimal("4493"), balances.last());

        // given first during the day, then again once it was over
        AccountBalances both = new AccountBalances(List.of(new Confirmed(december(10), true, 2, new BigDecimal("4500")),
                confirmed(10, 1, "5000")), List.of(movement(10, 2, "-500")));
        assertEquals(List.of(), both.differences());
        assertEquals(new BigDecimal("4500"), both.last());
    }

    @Test
    void testAnOlderStatementUploadedLaterDoesNotChangeTheBalance() {
        AccountBalances balances = new AccountBalances(List.of(confirmed(10, 1, "5000")),
                List.of(movement(9, 1, "-100"), movement(3, 2, "-40")));

        assertEquals(new BigDecimal("5000"), balances.last());
        assertEquals(new BigDecimal("5140"), balances.on(december(2)));
    }

    @Test
    void testADifferenceIsVisibleUntilTheMissingRowsAreThere() {
        List<Confirmed> confirmed = List.of(confirmed(20, 2, "4000"), confirmed(10, 1, "5000"));
        Movement known = movement(15, 2, "-300");

        AccountBalances gap = new AccountBalances(confirmed, List.of(known));
        assertEquals(List.of(new DifferenceDto(december(20), new BigDecimal("-700"))), gap.differences());
        assertEquals(new BigDecimal("4000"), gap.last());

        AccountBalances filled = new AccountBalances(confirmed, List.of(known, movement(12, 3, "-700.00")));
        assertEquals(List.of(), filled.differences());
        assertEquals(0, new BigDecimal("4000").compareTo(filled.last()));
    }
}
