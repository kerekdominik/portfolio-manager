package com.portfolio.service.impl;

import com.portfolio.service.impl.AccountMoney.Dated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;

/**
 * The money between the bank and the portfolio. All figures are in the main currency, null if a rate is not known.
 *
 * @param manual          of Manual in dollars, because all prices there are in dollars
 * @param withoutData     sent to investment accounts that have no data in the app, less what came back. In the main currency
 *                        at the rate of the day it was sent, because nobody knows what it became there
 * @param paidFromOutside in dollars, for purchases that the user said were paid from a bank account that is not in the app
 */
record InvestmentMoney(AccountMoney manual, AccountMoney withoutData, List<Dated> paidFromOutside, RatesTo main) {

    BigDecimal brokerCash(LocalDate day) {
        return ofDollars(manual.on(day), day);
    }

    BigDecimal onTheWay(LocalDate day) {
        return withoutData.on(day);
    }

    BigDecimal notInBank(LocalDate day) {
        return ofDollars(manual.notInBank(day), day);
    }

    /** All three together. */
    BigDecimal inTransit(LocalDate day) {
        BigDecimal ofManual = ofDollars(manual.on(day).subtract(manual.notInBank(day)), day);
        return ofManual == null ? null : ofManual.add(onTheWay(day));
    }

    /** What paid for purchases or came to the bank without the app knowing from where, each on its own day. */
    Stream<BigDecimal> newlyTracked(LocalDate after, LocalDate until) {
        return Stream.concat(
                within(withoutData.fromElsewhere(), after, until).map(Dated::amount),
                Stream.concat(within(manual.fromElsewhere(), after, until), within(paidFromOutside, after, until))
                        .map(one -> ofDollars(one.amount(), one.day())));
    }

    /** On the days after the first and until the second one. */
    private static Stream<Dated> within(List<Dated> all, LocalDate after, LocalDate until) {
        return all.stream().filter(one -> one.day().isAfter(after) && !one.day().isAfter(until));
    }

    private BigDecimal ofDollars(BigDecimal amount, LocalDate day) {
        return main.converted(amount, HoldingSnapshotJob.PRICE_CURRENCY, day);
    }
}
