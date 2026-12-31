package com.portfolio.service.impl;

import com.portfolio.dto.CashFlowDto;
import com.portfolio.dto.CashFlowDto.AccountBalanceDto;
import com.portfolio.dto.CashFlowDto.BalanceDto;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/** The cash flow of the joint accounts of a user, with who paid in how much and what is on them. */
@Service
@RequiredArgsConstructor
public class JointCashFlowService {

    private static final int CENTS = 2;

    private final CashFlowSource source;
    private final CashFlowService cashFlow;
    private final BankTransactionService transactions;
    private final ExchangeRateService exchangeRates;

    /**
     * @param from      null, together with to, for the month of the newest data
     * @param accountId null for all joint accounts
     */
    public CashFlowDto cashFlow(User user, LocalDate from, LocalDate to, Long accountId) {
        CashFlowData data = source.loadJoint(user, from, to, accountId);
        return cashFlow.figures(user, data, balance(user, data), null);
    }

    /** That of the newest data, whatever the period is. Accounts without data are not in the sum. */
    private BalanceDto balance(User user, CashFlowData data) {
        List<AccountBalanceDto> balances = data.chosen().stream()
                .map(account -> balance(user, account, data.coverage().get(account.getId()).until())).toList();
        List<AccountBalanceDto> withData = balances.stream().filter(one -> one.day() != null).toList();
        boolean known = !withData.isEmpty() && withData.stream().allMatch(one -> one.converted() != null);
        return new BalanceDto(known ? withData.stream().map(AccountBalanceDto::converted).reduce(BigDecimal.ZERO, BigDecimal::add) : null,
                balances);
    }

    private AccountBalanceDto balance(User user, BankAccount account, LocalDate day) {
        BigDecimal amount = day == null ? null : transactions.balance(account);
        BigDecimal converted = amount == null ? null
                : exchangeRates.rate(account.getCurrency(), user.getMainCurrency().name(), day)
                .map(rate -> amount.multiply(rate.rate()).setScale(CENTS, RoundingMode.HALF_UP)).orElse(null);
        return new AccountBalanceDto(account.getId(), day, amount, converted);
    }
}
