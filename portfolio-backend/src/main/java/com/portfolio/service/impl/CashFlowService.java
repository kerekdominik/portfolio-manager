package com.portfolio.service.impl;

import com.portfolio.dto.CashFlowDto;
import com.portfolio.dto.CashFlowDto.AccountDataDto;
import com.portfolio.dto.CashFlowDto.IncompleteDto;
import com.portfolio.dto.statement.TransferPairDto;
import com.portfolio.dto.statement.TransferPairDto.PairType;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.CategoryType;
import com.portfolio.exception.NotFoundException;
import com.portfolio.mapper.CategoryMapper;
import com.portfolio.repository.BankAccountRepository;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.ConfirmedBalanceRepository;
import com.portfolio.repository.StatementImportRepository;
import com.portfolio.service.impl.DataCoverage.Span;
import com.portfolio.service.impl.ExchangeRateService.DayRate;
import com.portfolio.service.impl.ExchangeRateService.Rates;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** What came in, went out, was saved and was invested on the personal accounts of a user. */
@Service
@RequiredArgsConstructor
public class CashFlowService {

    private static final int FIRST_YEAR = 2000;
    /** The ECB publishes on working days; around Easter five days pass between two rates. */
    private static final int LONGEST_GAP = 5;
    private static final int CENTS = 2;

    private final BankAccountRepository accounts;
    private final BankTransactionRepository transactions;
    private final StatementImportRepository imports;
    private final ConfirmedBalanceRepository confirmedBalances;
    private final OwnTransferService ownTransfers;
    private final ExchangeRateService exchangeRates;
    private final CategoryMapper categoryMapper;
    private final Clock clock;

    private record Period(LocalDate from, LocalDate to) {
        private static Period of(YearMonth month) {
            return new Period(month.atDay(1), month.atEndOfMonth());
        }
    }

    /** What was added up, and what could not be. */
    private record Result(CashFlowTotals totals, int withoutCategory, int withoutRate, LocalDate oldRateDay) {
    }

    /**
     * @param from      null, together with to, for the month of the newest data
     * @param accountId null for all personal accounts
     */
    public CashFlowDto cashFlow(User user, LocalDate from, LocalDate to, Long accountId) {
        LocalDate today = LocalDate.now(clock);
        check(from, to, today);
        List<BankAccount> personal = accounts.findByUserOrderById(user).stream().filter(account -> !account.isJoint()).toList();
        List<BankAccount> chosen = accountId == null ? personal : List.of(personal.stream()
                .filter(account -> account.getId().equals(accountId)).findFirst()
                .orElseThrow(() -> new NotFoundException("Bank account not found")));
        Map<Long, DataCoverage> coverage = coverage(user, personal);
        Period period = from == null ? newestMonth(chosen, coverage, today) : new Period(from, to);

        List<BankTransaction> found = transactions.findCompletedBetween(chosen, period.from().atStartOfDay(),
                period.to().plusDays(1).atStartOfDay());
        Result result = addUp(user, chosen, period, found);
        CashFlowTotals totals = result.totals();
        return new CashFlowDto(period.from(), period.to(), user.getMainCurrency(), found.size(),
                rounded(totals.in()), rounded(totals.out()), rounded(totals.saved()), totals.savingsRate(),
                rounded(totals.invested()), rounded(totals.fees()),
                totals.spending().stream().map(one -> categoryMapper.toSpending(one.category(), rounded(one.amount()))).toList(),
                result.withoutCategory(), result.withoutRate(), result.oldRateDay(),
                personal.stream().map(account -> toDto(account, coverage.get(account.getId()))).toList(),
                incomplete(chosen, coverage, period, today));
    }

    private static void check(LocalDate from, LocalDate to, LocalDate today) {
        if (from == null && to == null) {
            return;
        }
        if (from == null || to == null) {
            throw refused("Choose both the first and the last day");
        }
        if (from.isAfter(to)) {
            throw refused("The first day must not be after the last day");
        }
        // next year, because it can already have begun where the user is
        if (from.getYear() < FIRST_YEAR || to.getYear() > today.getYear() + 1) {
            throw refused("Choose days between " + FIRST_YEAR + " and the end of next year");
        }
    }

    private static ResponseStatusException refused(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
    }

    /** The current month if there is no data, or if it goes that far. */
    private static Period newestMonth(List<BankAccount> chosen, Map<Long, DataCoverage> coverage, LocalDate today) {
        LocalDate newest = chosen.stream().map(account -> coverage.get(account.getId()).until()).filter(Objects::nonNull)
                .max(Comparator.naturalOrder()).filter(day -> day.isBefore(today)).orElse(today);
        return Period.of(YearMonth.from(newest));
    }

    /** An OTP statement says how far it goes. For Revolut only its last transaction is known. */
    private Map<Long, DataCoverage> coverage(User user, List<BankAccount> personal) {
        Map<Long, LocalDate> lastDays = new HashMap<>();
        confirmedBalances.findByUser(user).forEach(balance -> lastDays.put(balance.getStatementImport().getId(), balance.getDay()));
        Map<Long, List<Span>> spans = imports.findByUser(user).stream().collect(Collectors.groupingBy(
                one -> one.getAccount().getId(), Collectors.mapping(one -> span(one, lastDays.get(one.getId())), Collectors.toList())));
        return personal.stream().map(BankAccount::getId)
                .collect(Collectors.toMap(id -> id, id -> new DataCoverage(spans.getOrDefault(id, List.of()))));
    }

    private static Span span(StatementImport statementImport, LocalDate lastDay) {
        LocalDate lastRow = statementImport.getLastDay();
        return new Span(statementImport.getFirstDay(), lastDay == null || lastDay.isBefore(lastRow) ? lastRow : lastDay);
    }

    private Result addUp(User user, List<BankAccount> chosen, Period period, List<BankTransaction> found) {
        String main = user.getMainCurrency().name();
        Set<String> currencies = Stream.concat(Stream.of(main), chosen.stream().map(BankAccount::getCurrency)).collect(Collectors.toSet());
        Rates rates = exchangeRates.between(currencies, period.from(), period.to());
        Map<Long, Category> categories = categories(user, found);

        CashFlowTotals totals = new CashFlowTotals();
        int withoutCategory = 0;
        int withoutRate = 0;
        LocalDate oldRateDay = null;
        for (BankTransaction transaction : found) {
            Category category = categories.get(transaction.getId());
            if (category == null) {
                withoutCategory++;
            } else if (category.getType() != CategoryType.TRANSFER || transaction.getFee().signum() != 0) {
                LocalDate day = transaction.getCompletedAt().toLocalDate();
                Optional<DayRate> rate = rates.rate(transaction.getAccount().getCurrency(), main, day);
                if (rate.isEmpty()) {
                    withoutRate++;
                    continue;
                }
                totals.add(category, transaction.getAmount().multiply(rate.get().rate()));
                totals.addFee(transaction.getFee().multiply(rate.get().rate()));
                oldRateDay = laterOldDay(oldRateDay, rate.get().day(), day);
            }
        }
        return new Result(totals, withoutCategory, withoutRate, oldRateDay);
    }

    private static LocalDate laterOldDay(LocalDate before, LocalDate rateDay, LocalDate day) {
        boolean old = rateDay.plusDays(LONGEST_GAP).isBefore(day);
        return old && (before == null || rateDay.isAfter(before)) ? rateDay : before;
    }

    /** What each transaction counts as, by its id. One without a category is missing. */
    private Map<Long, Category> categories(User user, List<BankTransaction> found) {
        Map<Long, TransferPairDto> pairs = ownTransfers.pairsOf(user);
        Set<Long> moves = moves(found);
        Map<PairType, Category> ofPairs = new EnumMap<>(PairType.class);
        Map<Long, Category> categories = new HashMap<>();
        for (BankTransaction transaction : found) {
            TransferPairDto pair = pairs.get(transaction.getId());
            PairType type = moves.contains(transaction.getId()) ? PairType.OWN_TRANSFER : typeOf(pair);
            Category category = type == null ? transaction.getCategory()
                    : ofPairs.computeIfAbsent(type, ownTransfers::categoryOf);
            if (category != null) {
                categories.put(transaction.getId(), category);
            }
        }
        return categories;
    }

    /** Moves to and from pockets are only found if they have a fee, which counts like that of an own transfer. */
    private Set<Long> moves(List<BankTransaction> found) {
        List<BankTransaction> candidates = found.stream()
                .filter(transaction -> transaction.getCategory() == null && transaction.getFee().signum() != 0).toList();
        return candidates.isEmpty() ? Set.of() : transactions.findMoves(candidates);
    }

    private static PairType typeOf(TransferPairDto pair) {
        return pair == null ? null : pair.type();
    }

    private static AccountDataDto toDto(BankAccount account, DataCoverage coverage) {
        return new AccountDataDto(account.getId(), account.getName(), account.getCurrency(), coverage.from(), coverage.until());
    }

    private static List<IncompleteDto> incomplete(List<BankAccount> chosen, Map<Long, DataCoverage> coverage, Period period, LocalDate today) {
        return chosen.stream().map(BankAccount::getId)
                .map(id -> new IncompleteDto(id, coverage.get(id).incompleteMonths(period.from(), period.to(), today)))
                .filter(account -> !account.months().isEmpty()).toList();
    }

    private static BigDecimal rounded(BigDecimal amount) {
        return amount.setScale(CENTS, RoundingMode.HALF_UP);
    }
}
