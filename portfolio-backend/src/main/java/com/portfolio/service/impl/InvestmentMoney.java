package com.portfolio.service.impl;

import com.portfolio.service.impl.AccountMoney.Dated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;

/**
 * The money between the bank and the portfolio, in the main currency. Each amount is converted at the rate of its own day.
 *
 * @param manual          of Manual
 * @param withoutData     sent to investment accounts that have no data in the app, less what came back
 * @param paidFromOutside for purchases that the user said were paid from a bank account that is not in the app
 */
record InvestmentMoney(AccountMoney manual, AccountMoney withoutData, List<Dated> paidFromOutside) {

    /** Broker cash and money on the way, less what is not in the bank data yet. */
    BigDecimal underway(LocalDate day) {
        return manual.on(day).add(withoutData.on(day)).subtract(manual.notInBank(day));
    }

    /** What paid for purchases, or came to the bank, from where the app does not know. On the days after the first and until the second one. */
    BigDecimal newlyTracked(LocalDate after, LocalDate until) {
        return Stream.of(manual.fromElsewhere(), withoutData.fromElsewhere(), paidFromOutside).flatMap(List::stream)
                .filter(one -> one.day().isAfter(after) && !one.day().isAfter(until))
                .map(Dated::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
