package com.portfolio.service.impl;

import com.portfolio.dto.NetWorthDto;
import com.portfolio.dto.NetWorthDto.MonthWorthDto;
import com.portfolio.dto.NetWorthDto.RunwayDto;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.User;
import com.portfolio.service.impl.AccountHistories.AccountHistory;
import com.portfolio.service.impl.CashFlowEntries.Period;
import com.portfolio.service.impl.ExchangeRateService.DayRate;
import com.portfolio.service.impl.ExchangeRateService.Rates;
import com.portfolio.service.impl.PortfolioHistory.Value;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Works out what a user has at the bank and in the portfolio together, and how much of its change was gained. */
@Service
@RequiredArgsConstructor
public class NetWorthService {

    private static final int CENTS = 2;
    private static final int RUNWAY_DIGITS = 1;
    private static final int MONTHS_SHOWN = 6;

    private final AccountHistories accountHistories;
    private final PortfolioHistories portfolioHistories;
    private final InvestmentMoneyHistories investmentMoney;
    private final ExchangeRateService exchangeRates;

    /** @param data of all personal accounts */
    NetWorthDto netWorth(User user, CashFlowData data) {
        LocalDate end = earlier(data.period().to(), data.today());
        LocalDate start = earlier(data.period().from().minusDays(1), end);
        List<AccountHistory> accounts = data.personal().stream()
                .filter(account -> data.coverage().get(account.getId()).from() != null)
                .map(account -> accountHistories.of(account, data.coverage().get(account.getId()).from())).toList();
        LocalDate cashSince = accounts.stream().map(AccountHistory::from).min(Comparator.naturalOrder()).orElse(null);
        List<YearMonth> months = monthsShown(cashSince, end);
        Set<LocalDate> days = Stream.concat(Stream.of(start, end), months.stream().map(month -> earlier(month.atEndOfMonth(), end)))
                .collect(Collectors.toSet());
        PortfolioHistory portfolio = portfolioHistories.of(user, cashSince, days);
        MainCurrencyRates rates = new MainCurrencyRates(rates(user, accounts, days, cashSince), user.getMainCurrency().name());
        LocalDate bankUntil = data.coverage().values().stream().map(DataCoverage::until).filter(Objects::nonNull)
                .max(Comparator.naturalOrder()).orElse(null);
        InvestmentMoney money = investmentMoney.of(data.personal(), portfolio, cashSince, bankUntil, rates).orElse(null);
        Worth worth = new Worth(accounts, cashSince, portfolio, money, rates);

        BigDecimal cash = worth.cash(end);
        BigDecimal holdings = worth.portfolio(end);
        BigDecimal openings = worth.openings(start, end);
        List<BankTransaction> outside = data.entries().movedOutside(data.period()).toList();
        BigDecimal movedIn = left(data, outside.stream().filter(one -> one.getAmount().signum() > 0)).map(BigDecimal::negate).orElse(null);
        BigDecimal movedOut = left(data, outside.stream().filter(one -> one.getAmount().signum() < 0)).orElse(null);
        BigDecimal betweenAccounts = left(data, data.entries().movedHalfway(data.period())).orElse(null);
        BigDecimal ownedAlready = worth.ownedAlready(start, end);
        BigDecimal underway = worth.underway(end);
        boolean marketGainsMissing = !portfolio.isKnownOn(start);
        BigDecimal fromInvestments = marketGainsMissing ? data.entries().totals(data.period()).invested()
                : minus(minus(plus(holdings, underway), plus(worth.portfolio(start), worth.underway(start))), ownedAlready);
        BigDecimal changeOfCash = minus(cash, worth.trackedCash(start));
        BigDecimal movedAway = minus(plus(movedOut, betweenAccounts), plus(openings, movedIn));
        BigDecimal gain = plus(plus(changeOfCash, movedAway), fromInvestments);
        return new NetWorthDto(end, rounded(plus(plus(cash, holdings), underway)), rounded(cash), rounded(holdings),
                rounded(worth.ofMoney(end, one -> one.manual().on(end))), rounded(worth.ofMoney(end, one -> one.withoutData().on(end))),
                rounded(worth.ofMoney(end, one -> one.manual().notInBank(end))), rounded(gain),
                marketGainsMissing, portfolio.since(), rounded(plus(plus(openings, ownedAlready), movedIn)), rounded(movedOut), rounded(betweenAccounts),
                portfolio.withoutPrice(end), worth.oldRateDay(end), runway(data, cash),
                months.stream().map(month -> month(data, worth, month, earlier(month.atEndOfMonth(), end))).toList());
    }

    private static MonthWorthDto month(CashFlowData data, Worth worth, YearMonth month, LocalDate day) {
        return new MonthWorthDto(month, rounded(worth.cash(day)), rounded(worth.portfolio(day)), rounded(worth.underway(day)), data.isComplete(month));
    }

    /** Up to six, the oldest first, from the first one with bank data on. */
    private static List<YearMonth> monthsShown(LocalDate cashSince, LocalDate end) {
        if (cashSince == null) {
            return List.of();
        }
        YearMonth last = YearMonth.from(end);
        return Stream.iterate(last.minusMonths(MONTHS_SHOWN - 1L), month -> !month.isAfter(last), month -> month.plusMonths(1))
                .filter(month -> !month.isBefore(YearMonth.from(cashSince))).toList();
    }

    private Rates rates(User user, List<AccountHistory> accounts, Set<LocalDate> days, LocalDate cashSince) {
        Set<String> currencies = Stream.concat(Stream.of(user.getMainCurrency().name(), HoldingSnapshotJob.PRICE_CURRENCY),
                accounts.stream().map(one -> one.account().getCurrency())).collect(Collectors.toSet());
        // everything invested since the bank data starts is converted at the rate of its own day
        LocalDate first = Stream.concat(days.stream(), Stream.ofNullable(cashSince)).min(Comparator.naturalOrder()).orElseThrow();
        return exchangeRates.between(currencies, first,
                days.stream().max(Comparator.naturalOrder()).orElseThrow());
    }

    /** What the transfers took from the accounts, each converted at the rate of its own day. Empty if a rate is not known. */
    private static Optional<BigDecimal> left(CashFlowData data, Stream<BankTransaction> transfers) {
        return Optional.ofNullable(sum(transfers.map(transfer -> {
            DayRate rate = data.entries().rate(transfer);
            return rate == null ? null : transfer.getAmount().negate().multiply(rate.rate());
        })));
    }

    private static RunwayDto runway(CashFlowData data, BigDecimal cash) {
        int months = data.fullMonths().size();
        BigDecimal out = data.fullMonths().stream().map(month -> data.entries().totals(Period.of(month)).out())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (cash == null || out.signum() <= 0) {
            return null;
        }
        return new RunwayDto(cash.max(BigDecimal.ZERO).multiply(BigDecimal.valueOf(months)).divide(out, RUNWAY_DIGITS, RoundingMode.HALF_UP),
                months);
    }

    /** The accounts, the portfolio and the money between them in the main currency. Anything that cannot be converted makes the sum unknown. */
    private record Worth(List<AccountHistory> accounts, LocalDate cashSince, PortfolioHistory portfolio, InvestmentMoney money,
                         MainCurrencyRates rates) {

        /** @return null also before the first day with bank data */
        private BigDecimal cash(LocalDate day) {
            return cashSince != null && day.isBefore(cashSince) ? null : trackedCash(day);
        }

        /** An account counts from the first day of its data on. */
        private BigDecimal trackedCash(LocalDate day) {
            return sum(accounts.stream().map(one -> rates.converted(one.on(day), one.account().getCurrency(), day)));
        }

        /** @return null also before the first saved day */
        private BigDecimal portfolio(LocalDate day) {
            return portfolio.isKnownOn(day) ? converted(portfolio.on(day)) : null;
        }

        /** What was on the accounts whose data starts on one of the days after the first and until the second one. */
        private BigDecimal openings(LocalDate after, LocalDate until) {
            return sum(accounts.stream().filter(one -> one.from().isAfter(after) && !one.from().isAfter(until))
                    .map(one -> rates.converted(one.opening(), one.account().getCurrency(), one.from())));
        }

        private BigDecimal ownedAlready(LocalDate after, LocalDate until) {
            LocalDate since = portfolio.since();
            if (since == null) {
                return BigDecimal.ZERO;
            }
            BigDecimal paid = money == null ? null : money.newlyTracked(after.isBefore(since) ? since : after, until);
            return plus(converted(portfolio.newlyTracked(after, until)), paid);
        }

        /** @return null also before the first saved day, like the portfolio */
        private BigDecimal underway(LocalDate day) {
            return ofMoney(day, one -> one.underway(day));
        }

        private BigDecimal ofMoney(LocalDate day, Function<InvestmentMoney, BigDecimal> figure) {
            return money != null && portfolio.isKnownOn(day) ? figure.apply(money) : null;
        }

        private LocalDate oldRateDay(LocalDate day) {
            Stream<String> used = Stream.concat(accounts.stream().map(one -> one.account().getCurrency()),
                    portfolio.isKnownOn(day) ? portfolio.on(day).stream().map(Value::currency) : Stream.empty());
            return used.distinct().flatMap(one -> rates.rates().rate(one, rates.currency(), day).stream()).map(DayRate::day)
                    .filter(rateDay -> CashFlowTotals.isOld(rateDay, day)).min(Comparator.naturalOrder()).orElse(null);
        }

        private BigDecimal converted(List<Value> values) {
            return sum(values.stream().map(one -> rates.converted(one.amount(), one.currency(), one.day())));
        }
    }

    /** @return null if one of them is not known */
    private static BigDecimal sum(Stream<BigDecimal> amounts) {
        List<BigDecimal> all = amounts.toList();
        return all.stream().anyMatch(Objects::isNull) ? null : all.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal plus(BigDecimal one, BigDecimal other) {
        return sum(Stream.of(one, other));
    }

    private static BigDecimal minus(BigDecimal one, BigDecimal other) {
        return one == null || other == null ? null : one.subtract(other);
    }

    private static BigDecimal rounded(BigDecimal amount) {
        return amount == null ? null : amount.setScale(CENTS, RoundingMode.HALF_UP);
    }

    private static LocalDate earlier(LocalDate one, LocalDate other) {
        return one.isBefore(other) ? one : other;
    }
}
