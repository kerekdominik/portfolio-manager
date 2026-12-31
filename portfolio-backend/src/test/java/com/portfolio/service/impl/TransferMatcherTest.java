package com.portfolio.service.impl;

import com.portfolio.entity.enums.Bank;
import com.portfolio.entity.enums.TransactionKind;
import com.portfolio.service.impl.TransferMatcher.Pair;
import com.portfolio.service.impl.TransferMatcher.Side;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TransferMatcherTest {

    private static final LocalDateTime NOON = LocalDateTime.of(2026, 12, 10, 12, 0);

    /** Named by its account and amount. The account says which bank it is at. */
    private static Side side(String account, String currency, String amount, LocalDateTime startedAt, TransactionKind kind) {
        return new Side(account + " " + amount, account, account.startsWith("otp") ? Bank.OTP : Bank.REVOLUT, currency,
                startedAt, new BigDecimal(amount), kind, false);
    }

    private static Side transfer(String account, String amount, LocalDateTime startedAt) {
        return side(account, "HUF", amount, startedAt, TransactionKind.TRANSFER);
    }

    private static List<String> match(Side... sides) {
        return TransferMatcher.match(List.of(sides), (one, other) -> false).stream().map(TransferMatcherTest::name).toList();
    }

    private static String name(Pair pair) {
        return pair.outgoing().id() + " > " + pair.incoming().id();
    }

    @Test
    void testPairsAtRevolutStartInTheSameSecond() {
        assertEquals(List.of("a -500 > b 500.00"), match(transfer("a", "-500", NOON), transfer("b", "500.00", NOON)));
        assertEquals(List.of(), match(transfer("a", "-500", NOON), transfer("b", "500", NOON.plusSeconds(1))));
        assertEquals(List.of(), match(transfer("a", "-500", NOON), transfer("a", "500", NOON)));
        assertEquals(List.of(), match(transfer("a", "-500", NOON), transfer("b", "-500", NOON)));
        assertEquals(List.of(), match(transfer("a", "-500", NOON), transfer("b", "400", NOON)));
    }

    @Test
    void testAmountsMayDifferOnlyBetweenCurrencies() {
        Side forints = side("a", "HUF", "-4000", NOON, TransactionKind.EXCHANGE);
        Side euros = side("b", "EUR", "10", NOON, TransactionKind.EXCHANGE);
        assertEquals(List.of("a -4000 > b 10"), match(forints, euros));
        // which of the two it was cannot be known
        assertEquals(List.of(), match(forints, euros, side("c", "CHF", "9", NOON, TransactionKind.EXCHANGE)));
        // the equal ones are paired first
        assertEquals(List.of("a -500 > c 500", "a -4000 > b 10"), match(forints, euros,
                side("a", "HUF", "-500", NOON, TransactionKind.EXCHANGE), side("c", "HUF", "500", NOON, TransactionKind.EXCHANGE)));
    }

    @Test
    void testPairsBetweenBanksAreAtMostThreeDaysApart() {
        assertEquals(List.of("otp -500 > a 500"), match(transfer("otp", "-500", NOON), transfer("a", "500", NOON.plusDays(3).plusHours(5))));
        assertEquals(List.of("a -500 > otp 500"), match(transfer("otp", "500", NOON), transfer("a", "-500", NOON.minusDays(3))));
        assertEquals(List.of(), match(transfer("otp", "-500", NOON), transfer("a", "500", NOON.plusDays(4))));
        assertEquals(List.of(), match(transfer("otp", "-500", NOON), side("a", "EUR", "500", NOON, TransactionKind.TRANSFER)));
        assertEquals(List.of("otp1 -500 > otp2 500"), match(transfer("otp1", "-500", NOON), transfer("otp2", "500", NOON.plusDays(1))));
    }

    @Test
    void testTheNearestInTimeIsPairedAndEachOnlyOnce() {
        assertEquals(List.of("otp -500 > b 500"), match(transfer("otp", "-500", NOON),
                transfer("a", "500", NOON.plusDays(2)), transfer("b", "500", NOON.minusHours(1))));
    }

    @Test
    void testACardPaymentPairsOnlyWithRevolut() {
        Side topUp = side("otp1", "HUF", "-500", NOON, TransactionKind.CARD);
        assertEquals(List.of("otp1 -500 > a 500"), match(topUp, transfer("a", "500", NOON)));
        assertEquals(List.of(), match(topUp, transfer("otp2", "500", NOON)));
    }

    @Test
    void testMoneyFromAnotherBankDoesNotArriveInAPocket() {
        Side pocket = new Side("pocket", "a", Bank.REVOLUT, "HUF", NOON, new BigDecimal("500"), TransactionKind.TRANSFER, true);
        assertEquals(List.of(), match(transfer("otp", "-500", NOON), pocket));
        assertEquals(List.of("b -500 > pocket"), match(transfer("b", "-500", NOON), pocket));
    }

    @Test
    void testAnUndonePairLeavesRoomForAnother() {
        List<Side> sides = List.of(transfer("otp", "-500", NOON), transfer("a", "500", NOON), transfer("b", "500", NOON.plusDays(1)));
        assertEquals(List.of("otp -500 > b 500"), TransferMatcher.match(sides, (one, other) -> other.id().equals("a 500"))
                .stream().map(TransferMatcherTest::name).toList());
    }
}
