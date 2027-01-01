package com.portfolio.service.impl;

import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.enums.InvestmentAccount;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.service.impl.AccountMoney.Dated;
import com.portfolio.service.impl.AccountMoney.Kind;
import com.portfolio.service.impl.AccountMoney.Payment;
import com.portfolio.service.impl.PortfolioHistory.Purchase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** Finds what went between the bank and the investment accounts. */
@Component
@RequiredArgsConstructor
class InvestmentMoneyHistories {

    private final BankTransactionRepository transactions;

    /**
     * Only from the first day with bank data on: what was bought or sold before has nothing to be counted against.
     *
     * @param accounts  the personal ones
     * @param bankSince the first day with bank data, null without any
     * @param bankUntil the last one
     * @return empty if an exchange rate is not known
     */
    Optional<InvestmentMoney> of(List<BankAccount> accounts, PortfolioHistory portfolio, LocalDate bankSince, LocalDate bankUntil,
                                 MainCurrencyRates rates) {
        if (bankSince == null) {
            return Optional.of(new InvestmentMoney(new AccountMoney(List.of(), null), new AccountMoney(List.of(), null), List.of()));
        }
        List<BankTransaction> invested = transactions.findInvested(accounts);
        List<Purchase> bought = portfolio.purchases().values().stream()
                .filter(purchase -> purchase.day() != null && !purchase.day().isBefore(bankSince)).toList();
        List<Payment> manual = Stream.of(
                invested.stream().filter(one -> one.getInvestedIn() == InvestmentAccount.MANUAL).map(one -> transfer(one, rates)),
                bought.stream().filter(purchase -> !purchase.paidFromOutside())
                        .map(purchase -> payment(purchase.day(), Kind.PURCHASE, purchase.cost().negate(), rates)),
                portfolio.sales().values().stream().flatMap(List::stream).filter(sale -> !sale.getDay().isBefore(bankSince))
                        .map(sale -> new Payment(sale.getDay(), Kind.SALE,
                                rates.converted(sale.getQuantity().multiply(sale.getPrice()), sale.getPriceCurrency(), sale.getDay()))))
                .flatMap(one -> one).toList();
        // those without a place count here too: the money left the bank for an investment account, and the user is asked which
        List<Payment> withoutData = invested.stream().filter(one -> one.getInvestedIn() != InvestmentAccount.MANUAL)
                .map(one -> transfer(one, rates)).toList();
        List<Payment> fromOutside = bought.stream().filter(Purchase::paidFromOutside)
                .map(purchase -> payment(purchase.day(), Kind.PURCHASE, purchase.cost(), rates)).toList();
        if (Stream.of(manual, withoutData, fromOutside).flatMap(List::stream).anyMatch(one -> one.amount() == null)) {
            return Optional.empty();
        }
        return Optional.of(new InvestmentMoney(new AccountMoney(manual, bankUntil), new AccountMoney(withoutData, bankUntil),
                fromOutside.stream().map(one -> new Dated(one.day(), one.amount())).toList()));
    }

    private static Payment transfer(BankTransaction transaction, MainCurrencyRates rates) {
        LocalDate day = transaction.getCompletedAt().toLocalDate();
        return new Payment(day, Kind.TRANSFER, rates.converted(transaction.getAmount().negate(), transaction.getAccount().getCurrency(), day));
    }

    private static Payment payment(LocalDate day, Kind kind, BigDecimal dollars, MainCurrencyRates rates) {
        return new Payment(day, kind, rates.converted(dollars, HoldingSnapshotJob.PRICE_CURRENCY, day));
    }
}
