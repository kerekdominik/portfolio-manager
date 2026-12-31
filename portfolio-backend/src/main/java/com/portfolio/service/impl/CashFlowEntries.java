package com.portfolio.service.impl;

import com.portfolio.dto.statement.TransactionDto.Contribution;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.service.impl.ExchangeRateService.DayRate;
import com.portfolio.service.impl.ExchangeRateService.Rates;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Transactions with what is needed to add them up for any days among them.
 *
 * @param categories what each transaction counts as, by its id. One without a category is missing, and so is a contribution
 * @param contributions the money paid into joint accounts, by the id of the transaction
 * @param outside    the ids of own transfers from or to accounts that are not in the app
 * @param currency   the main currency
 */
record CashFlowEntries(List<BankTransaction> transactions, Map<Long, Category> categories, Map<Long, Contribution> contributions,
                       Set<Long> outside, Rates rates, String currency) {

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

    /** Only those that count as this category. */
    CashFlowEntries of(long categoryId) {
        return new CashFlowEntries(transactions.stream().filter(transaction -> {
            Category category = categories.get(transaction.getId());
            return category != null && category.getId() == categoryId;
        }).toList(), categories, contributions, outside, rates, currency);
    }

    /** Own transfers from or to accounts that are not in the app. */
    Stream<BankTransaction> movedOutside(Period period) {
        return within(period).filter(transaction -> outside.contains(transaction.getId()));
    }

    List<BankTransaction> newestFirst(Period period) {
        return within(period).sorted(Comparator.comparing(BankTransaction::getCompletedAt)
                .thenComparing(BankTransaction::getId).reversed()).toList();
    }

    /** @return the rate to the main currency on the day of the transaction, null if it is not known */
    DayRate rate(BankTransaction transaction) {
        return rates.rate(transaction.getAccount().getCurrency(), currency, transaction.getCompletedAt().toLocalDate()).orElse(null);
    }

    CashFlowTotals totals(Period period) {
        CashFlowTotals totals = new CashFlowTotals();
        within(period).forEach(transaction -> {
            Contribution contribution = contributions.get(transaction.getId());
            if (contribution == null) {
                totals.add(transaction, categories.get(transaction.getId()), rate(transaction));
            } else {
                totals.addContribution(transaction, contribution, rate(transaction));
            }
        });
        return totals;
    }
}
