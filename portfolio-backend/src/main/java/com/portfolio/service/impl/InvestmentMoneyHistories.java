package com.portfolio.service.impl;

import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.ManualSale;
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
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Finds what went between the bank and the investment accounts. */
@Component
@RequiredArgsConstructor
class InvestmentMoneyHistories {

    private final BankTransactionRepository transactions;

    /**
     * @param accounts the personal ones
     * @param coverage which days their statements cover, by their ids
     * @return empty if an exchange rate is not known
     */
    Optional<InvestmentMoney> of(List<BankAccount> accounts, Map<Long, DataCoverage> coverage, PortfolioHistory portfolio, RatesTo main) {
        List<BankTransaction> invested = accounts.isEmpty() ? List.of() : transactions.findInvested(accounts);
        RatesTo dollars = new RatesTo(HoldingSnapshotJob.PRICE_CURRENCY, main.rates());
        List<Payment> manual = Stream.of(transfers(invested, InvestmentMoneyHistories::isToManual, dollars),
                purchases(portfolio, purchase -> !purchase.paidFromOutside()), sales(portfolio)).flatMap(one -> one).toList();
        // those without a place count here too: the money left the bank for an investment account, and the user is asked which
        List<Payment> withoutData = transfers(invested, one -> !isToManual(one), main).toList();
        if (Stream.concat(manual.stream(), withoutData.stream()).anyMatch(one -> one.amount() == null)) {
            return Optional.empty();
        }
        LocalDate bankUntil = bankUntil(accounts, invested, coverage);
        return Optional.of(new InvestmentMoney(new AccountMoney(manual, bankUntil), new AccountMoney(withoutData, bankUntil),
                purchases(portfolio, Purchase::paidFromOutside).map(one -> new Dated(one.day(), one.amount().negate())).toList(), main));
    }

    private static boolean isToManual(BankTransaction transaction) {
        return transaction.getInvestedIn() == InvestmentAccount.MANUAL;
    }

    private static Stream<Payment> transfers(List<BankTransaction> invested, Predicate<BankTransaction> which, RatesTo rates) {
        return invested.stream().filter(which).map(one -> {
            LocalDate day = one.getCompletedAt().toLocalDate();
            return new Payment(day, Kind.TRANSFER, rates.converted(one.getAmount().negate(), one.getAccount().getCurrency(), day));
        });
    }

    private static Stream<Payment> purchases(PortfolioHistory portfolio, Predicate<Purchase> which) {
        return portfolio.purchases().values().stream().filter(portfolio::isTracked).filter(which)
                .map(purchase -> new Payment(purchase.day(), Kind.PURCHASE, purchase.cost().negate()));
    }

    private static Stream<Payment> sales(PortfolioHistory portfolio) {
        return portfolio.sales().values().stream().flatMap(List::stream).filter(portfolio::isTracked)
                .map(sale -> new Payment(sale.getDay(), Kind.SALE, proceeds(sale)));
    }

    private static BigDecimal proceeds(ManualSale sale) {
        return sale.getQuantity().multiply(sale.getPrice());
    }

    /**
     * Until when the data has every transfer: that of the accounts that money was invested from, or of all if it never was.
     *
     * @return null without any data
     */
    private static LocalDate bankUntil(List<BankAccount> accounts, List<BankTransaction> invested, Map<Long, DataCoverage> coverage) {
        Set<Long> payers = invested.stream().map(one -> one.getAccount().getId()).collect(Collectors.toSet());
        return accounts.stream().map(BankAccount::getId).filter(id -> payers.isEmpty() || payers.contains(id))
                .map(id -> coverage.get(id).until()).filter(Objects::nonNull).min(Comparator.naturalOrder()).orElse(null);
    }
}
