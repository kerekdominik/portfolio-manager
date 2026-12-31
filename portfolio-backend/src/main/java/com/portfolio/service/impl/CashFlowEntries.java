package com.portfolio.service.impl;

import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.service.impl.ExchangeRateService.Rates;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Transactions with what is needed to add them up for any days among them.
 *
 * @param categories what each transaction counts as, by its id. One without a category is missing
 * @param currency   the main currency
 */
record CashFlowEntries(List<BankTransaction> transactions, Map<Long, Category> categories, Rates rates, String currency) {

    /** Both days are part of it. */
    record Period(LocalDate from, LocalDate to) {
        static Period of(YearMonth month) {
            return new Period(month.atDay(1), month.atEndOfMonth());
        }

        /** The shortest one that has these months too. */
        Period withAll(List<YearMonth> months) {
            LocalDate first = from;
            LocalDate last = to;
            for (YearMonth month : months) {
                first = month.atDay(1).isBefore(first) ? month.atDay(1) : first;
                last = month.atEndOfMonth().isAfter(last) ? month.atEndOfMonth() : last;
            }
            return new Period(first, last);
        }

        /** @return whether it is exactly one month of the calendar */
        boolean isMonth() {
            return equals(of(YearMonth.from(from)));
        }

        private boolean has(LocalDate day) {
            return !day.isBefore(from) && !day.isAfter(to);
        }
    }

    private Stream<BankTransaction> within(Period period) {
        return transactions.stream().filter(transaction -> period.has(transaction.getCompletedAt().toLocalDate()));
    }

    int count(Period period) {
        return (int) within(period).count();
    }

    CashFlowTotals totals(Period period) {
        CashFlowTotals totals = new CashFlowTotals();
        within(period).forEach(transaction -> totals.add(transaction, categories.get(transaction.getId()),
                rates.rate(transaction.getAccount().getCurrency(), currency, transaction.getCompletedAt().toLocalDate()).orElse(null)));
        return totals;
    }
}
