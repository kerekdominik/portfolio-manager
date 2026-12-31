package com.portfolio.service.impl;

import com.portfolio.dto.CashFlowDto;
import com.portfolio.dto.CashFlowDto.AccountDataDto;
import com.portfolio.dto.CashFlowDto.CategoryAmountDto;
import com.portfolio.dto.CashFlowDto.CategoryChangeDto;
import com.portfolio.dto.CashFlowDto.ChangesDto;
import com.portfolio.dto.CashFlowDto.IncompleteDto;
import com.portfolio.dto.CashFlowDto.MonthDto;
import com.portfolio.dto.statement.TransferPairDto;
import com.portfolio.dto.statement.TransferPairDto.PairType;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import com.portfolio.exception.NotFoundException;
import com.portfolio.mapper.BankMapper;
import com.portfolio.mapper.CategoryMapper;
import com.portfolio.repository.BankAccountRepository;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.ConfirmedBalanceRepository;
import com.portfolio.repository.StatementImportRepository;
import com.portfolio.service.impl.CashFlowEntries.Period;
import com.portfolio.service.impl.CashFlowTotals.CategoryAmount;
import com.portfolio.service.impl.DataCoverage.Span;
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
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** What came in, went out, was saved and was invested on the personal accounts of a user. */
@Service
@RequiredArgsConstructor
public class CashFlowService {

    private static final int FIRST_YEAR = 2000;
    private static final int CENTS = 2;
    private static final int MONTHS_SHOWN = 6;
    private static final int MONTHS_COMPARED = 3;

    private final BankAccountRepository accounts;
    private final BankTransactionRepository transactions;
    private final StatementImportRepository imports;
    private final ConfirmedBalanceRepository confirmedBalances;
    private final OwnTransferService ownTransfers;
    private final ExchangeRateService exchangeRates;
    private final CategoryMapper categoryMapper;
    private final BankMapper bankMapper;
    private final Clock clock;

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

        DataCoverage together = new DataCoverage(chosen.stream().flatMap(account -> coverage.get(account.getId()).spans().stream()).toList());
        List<YearMonth> shown = monthsUpTo(YearMonth.from(period.to()), MONTHS_SHOWN, together);
        List<YearMonth> before = period.isMonth() ? monthsUpTo(YearMonth.from(period.from()).minusMonths(1), MONTHS_COMPARED, together) : List.of();
        CashFlowEntries entries = entries(user, chosen, Stream.concat(shown.stream(), before.stream())
                .reduce(period, Period::with, (one, other) -> other));
        CashFlowTotals totals = entries.totals(period);
        return new CashFlowDto(period.from(), period.to(), user.getMainCurrency(), entries.count(period),
                rounded(totals.in()), rounded(totals.out()), rounded(totals.saved()), totals.savingsRate(),
                rounded(totals.invested()), rounded(totals.fees()),
                toDtos(totals.spending()), toDtos(totals.income()),
                totals.withoutCategory(), rounded(totals.uncategorisedIn()),
                rounded(totals.uncategorisedOut()), totals.withoutRate(), totals.oldRateDay(),
                personal.stream().map(account -> toDto(account, coverage.get(account.getId()))).toList(),
                incomplete(chosen, coverage, period, today), months(entries, shown, incompleteAmong(shown, chosen, coverage, today)),
                period.isMonth() ? changes(entries, totals, before) : null);
    }

    private List<CategoryAmountDto> toDtos(List<CategoryAmount> amounts) {
        return amounts.stream().map(one -> categoryMapper.toAmount(one.category(), rounded(one.amount()))).toList();
    }

    /** Those with data, the oldest first. */
    private static List<YearMonth> monthsUpTo(YearMonth last, int count, DataCoverage data) {
        if (data.spans().isEmpty()) {
            return List.of();
        }
        YearMonth first = YearMonth.from(data.from());
        YearMonth newest = YearMonth.from(data.until());
        YearMonth end = last.isBefore(newest) ? last : newest;
        return Stream.iterate(end.minusMonths(count - 1L), month -> !month.isAfter(end), month -> month.plusMonths(1))
                .filter(month -> !month.isBefore(first)).toList();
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

    private CashFlowEntries entries(User user, List<BankAccount> chosen, Period period) {
        List<BankTransaction> found = transactions.findCompletedBetween(chosen, period.from().atStartOfDay(),
                period.to().plusDays(1).atStartOfDay());
        String main = user.getMainCurrency().name();
        Set<String> currencies = Stream.concat(Stream.of(main), chosen.stream().map(BankAccount::getCurrency)).collect(Collectors.toSet());
        return new CashFlowEntries(found, categories(user, found), exchangeRates.between(currencies, period.from(), period.to()), main);
    }

    private static List<MonthDto> months(CashFlowEntries entries, List<YearMonth> months, Set<YearMonth> incomplete) {
        return months.stream().map(month -> {
            CashFlowTotals totals = entries.totals(Period.of(month));
            return new MonthDto(month, rounded(totals.in()), rounded(totals.out()), !incomplete.contains(month), totals.leftOut());
        }).toList();
    }

    /** @param before the months to compare with. Without one there is nothing to say */
    private ChangesDto changes(CashFlowEntries entries, CashFlowTotals totals, List<YearMonth> before) {
        if (before.isEmpty()) {
            return new ChangesDto(0, 0, List.of());
        }
        List<CashFlowTotals> earlier = before.stream().map(month -> entries.totals(Period.of(month))).toList();
        Map<Long, Category> spentOn = new HashMap<>();
        Map<Long, BigDecimal> now = new HashMap<>();
        Map<Long, BigDecimal> usual = new HashMap<>();
        totals.spending().forEach(one -> {
            spentOn.put(one.category().getId(), one.category());
            now.put(one.category().getId(), one.amount());
        });
        earlier.stream().flatMap(month -> month.spending().stream()).forEach(one -> {
            spentOn.put(one.category().getId(), one.category());
            usual.merge(one.category().getId(), one.amount(), BigDecimal::add);
        });
        List<CategoryChangeDto> categories = spentOn.values().stream()
                .map(category -> categoryMapper.toChange(category, rounded(now.getOrDefault(category.getId(), BigDecimal.ZERO)),
                        usual.getOrDefault(category.getId(), BigDecimal.ZERO).divide(BigDecimal.valueOf(before.size()), CENTS, RoundingMode.HALF_UP)))
                .filter(change -> difference(change).signum() != 0)
                .sorted(Comparator.comparing(CashFlowService::difference).reversed().thenComparing(CategoryChangeDto::id)).toList();
        return new ChangesDto(before.size(), totals.leftOut() + earlier.stream().mapToInt(CashFlowTotals::leftOut).sum(), categories);
    }

    /** Whether more or less was spent does not matter. */
    private static BigDecimal difference(CategoryChangeDto change) {
        return change.amount().subtract(change.usual()).abs();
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

    private AccountDataDto toDto(BankAccount account, DataCoverage coverage) {
        return bankMapper.toDto(account, coverage.from(), coverage.until());
    }

    private static List<IncompleteDto> incomplete(List<BankAccount> chosen, Map<Long, DataCoverage> coverage, Period period, LocalDate today) {
        return chosen.stream().map(BankAccount::getId)
                .map(id -> new IncompleteDto(id, coverage.get(id).incompleteMonths(period.from(), period.to(), today)))
                .filter(account -> !account.months().isEmpty()).toList();
    }

    private static Set<YearMonth> incompleteAmong(List<YearMonth> months, List<BankAccount> chosen, Map<Long, DataCoverage> coverage,
                                                  LocalDate today) {
        return months.stream().filter(month -> !incomplete(chosen, coverage, Period.of(month), today).isEmpty()).collect(Collectors.toSet());
    }

    private static BigDecimal rounded(BigDecimal amount) {
        return amount.setScale(CENTS, RoundingMode.HALF_UP);
    }
}
