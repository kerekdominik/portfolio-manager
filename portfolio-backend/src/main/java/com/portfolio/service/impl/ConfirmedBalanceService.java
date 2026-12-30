package com.portfolio.service.impl;

import com.portfolio.entity.BankAccount;
import com.portfolio.entity.ConfirmedBalance;
import com.portfolio.entity.StatementImport;
import com.portfolio.exception.InvalidStatementException;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.ConfirmedBalanceRepository;
import com.portfolio.service.impl.AccountBalances.Confirmed;
import com.portfolio.service.impl.AccountBalances.Movement;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;

/** The balances of accounts whose statements have none. */
@Service
@RequiredArgsConstructor
class ConfirmedBalanceService {

    private static final int MOST_DIGITS = 13;
    private static final int MOST_DECIMALS = 2;
    /** Rows that are not saved yet come after all others. */
    private static final long NEXT_IMPORT = Long.MAX_VALUE;

    private final ConfirmedBalanceRepository confirmedBalanceRepository;
    private final BankTransactionRepository transactions;

    AccountBalances of(BankAccount account) {
        return including(List.of(), account);
    }

    /** @return the balance after the rows are added, null if none was confirmed yet */
    BigDecimal expected(BankAccount account, LocalDate day, List<StatementRow> added) {
        return including(added, account).on(day);
    }

    void save(StatementImport statementImport, LocalDate day, boolean dayOver, BigDecimal balance) {
        confirmedBalanceRepository.save(new ConfirmedBalance(statementImport, day, dayOver, balance));
    }

    static void validate(BigDecimal balance) {
        if (balance == null) {
            throw new InvalidStatementException("Type in the balance of the account");
        }
        // as long, because the exponent of a number can be close to the limit of an int
        if ((long) balance.precision() - balance.scale() > MOST_DIGITS || balance.stripTrailingZeros().scale() > MOST_DECIMALS) {
            throw new InvalidStatementException("The balance is not valid");
        }
    }

    private AccountBalances including(List<StatementRow> added, BankAccount account) {
        List<Confirmed> confirmed = confirmedBalanceRepository.findByAccount(account).stream()
                .map(given -> new Confirmed(given.getDay(), given.isDayOver(), given.getStatementImport().getId(), given.getBalance())).toList();
        Stream<Movement> saved = transactions.findByAccount(account).stream()
                .map(row -> new Movement(row.getCompletedAt().toLocalDate(), row.getStatementImport().getId(),
                        row.getAmount().subtract(row.getFee())));
        Stream<Movement> unsaved = added.stream()
                .map(row -> new Movement(row.completedAt().toLocalDate(), NEXT_IMPORT, row.amount().subtract(row.fee())));
        return new AccountBalances(confirmed, Stream.concat(saved, unsaved).toList());
    }
}
