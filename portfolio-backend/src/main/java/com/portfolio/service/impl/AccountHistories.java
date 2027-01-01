package com.portfolio.service.impl;

import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.enums.Bank;
import com.portfolio.repository.BankTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Finds what was on an account on any day. */
@Component
@RequiredArgsConstructor
class AccountHistories {

    /** As many as are needed to find the last balance if some were completed late. */
    private static final int LAST_ROWS = 10;

    private final BankTransactionRepository transactions;
    private final ConfirmedBalanceService confirmedBalances;

    /**
     * @param from    the first day of its data
     * @param balance at the end of a day, pockets included. Null if it is not known
     */
    record AccountHistory(BankAccount account, LocalDate from, Function<LocalDate, BigDecimal> balance) {

        /** Nothing before the first day of the data, because the account was not tracked yet. */
        BigDecimal on(LocalDate day) {
            return day.isBefore(from) ? BigDecimal.ZERO : balance.apply(day);
        }

        /** What was on it when its data starts. */
        BigDecimal opening() {
            return balance.apply(from.minusDays(1));
        }
    }

    /** @param from the first day of its data */
    AccountHistory of(BankAccount account, LocalDate from) {
        if (account.getBank() == Bank.OTP) {
            return new AccountHistory(account, from, confirmedBalances.of(account)::on);
        }
        // the pockets have a balance of their own
        List<List<BankTransaction>> parts = List.copyOf(transactions.findByAccount(account).stream()
                .sorted(Comparator.comparing(BankTransaction::getCompletedAt).thenComparing(BankTransaction::getId).reversed())
                .collect(Collectors.groupingBy(BankTransaction::isInPockets)).values());
        return new AccountHistory(account, from, day -> sum(parts, day));
    }

    private static BigDecimal sum(List<List<BankTransaction>> parts, LocalDate day) {
        BigDecimal sum = BigDecimal.ZERO;
        for (List<BankTransaction> newestFirst : parts) {
            BigDecimal balance = on(newestFirst, day);
            if (balance == null) {
                return null;
            }
            sum = sum.add(balance);
        }
        return sum;
    }

    private static BigDecimal on(List<BankTransaction> newestFirst, LocalDate day) {
        List<BankTransaction> until = newestFirst.stream().filter(row -> !row.getCompletedAt().toLocalDate().isAfter(day))
                .limit(LAST_ROWS).toList();
        return until.isEmpty() ? LastBalance.beforeAll(newestFirst) : LastBalance.of(until);
    }
}
