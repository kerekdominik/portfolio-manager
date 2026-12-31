package com.portfolio.service.impl;

import com.portfolio.dto.CashFlowDto;
import com.portfolio.dto.CashFlowDto.AccountDataDto;
import com.portfolio.dto.CashFlowDto.CategoryAmountDto;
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

        List<DataCoverage> data = chosen.stream().map(account -> coverage.get(account.getId())).toList();
        List<YearMonth> shown = monthsShown(period, data);
        List<YearMonth> compared = period.isMonth() ? monthsToCompare(period, data, today) : List.of();
        CashFlowEntries entries = entries(user, chosen, period.withAll(shown).withAll(compared));
        CashFlowTotals totals = entries.totals(period);
        return new CashFlowDto(period.from(), period.to(), user.getMainCurrency(), entries.count(period),
                rounded(totals.in()), rounded(totals.out()), rounded(totals.saved()), totals.savingsRate(),
                rounded(totals.invested()), rounded(totals.fees()),
                toDtos(totals.spending()), toDtos(totals.income()),
                totals.withoutCategory(), rounded(totals.uncategorisedIn()),
                rounded(totals.uncategorisedOut()), totals.withoutRate(), totals.oldRateDay(),
                personal.stream().map(account -> toDto(account, coverage.get(account.getId()))).toList(),
                incomplete(chosen, coverage, period, today), months(entries, shown, data, today),
                period.isMonth() ? changes(entries, totals, compared) : null);
    }

    private List<CategoryAmountDto> toDtos(List<CategoryAmount> amounts) {
        return amounts.stream().map(one -> categoryMapper.toAmount(one.category(), rounded(one.amount()))).toList();
    }

    /** Up to six, the oldest first, as far as there is data. */
    private static List<YearMonth> monthsShown(Period period, List<DataCoverage> data) {
        DataCoverage together = new DataCoverage(data.stream().flatMap(one -> one.spans().stream()).toList());
        if (together.spans().isEmpty()) {
            return List.of();
        }
        YearMonth first = YearMonth.from(together.from());
        YearMonth newest = YearMonth.from(together.until());
        YearMonth last = YearMonth.from(period.to());
        YearMonth end = last.isBefore(newest) ? last : newest;
        return lastMonths(end, MONTHS_SHOWN).filter(month -> !month.isBefore(first)).toList();
    }

    /**
     * Those of the three before that are complete for each account with data in the month itself. A month without a statement
     * would look like one without spending.
     */
    private static List<YearMonth> monthsToCompare(Period month, List<DataCoverage> data, LocalDate today) {
        List<DataCoverage> inUse = data.stream().filter(one -> one.touches(month.from(), month.to())).toList();
        return inUse.isEmpty() ? List.of() : lastMonths(YearMonth.from(month.from()).minusMonths(1), MONTHS_COMPARED)
                .filter(before -> inUse.stream().allMatch(one -> one.covers(before, today))).toList();
    }

    private static Stream<YearMonth> lastMonths(YearMonth last, int count) {
        return Stream.iterate(last.minusMonths(count - 1L), month -> month.plusMonths(1)).limit(count);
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

    private static List<MonthDto> months(CashFlowEntries entries, List<YearMonth> months, List<DataCoverage> data, LocalDate today) {
        return months.stream().map(month -> {
            CashFlowTotals totals = entries.totals(Period.of(month));
            // an account that starts later may not have existed
            boolean complete = data.stream().filter(one -> one.from() != null && !one.from().isAfter(month.atEndOfMonth()))
                    .allMatch(one -> one.covers(month, today));
            return new MonthDto(month, rounded(totals.in()), rounded(totals.out()), complete, totals.leftOut());
        }).toList();
    }

    private ChangesDto changes(CashFlowEntries entries, CashFlowTotals totals, List<YearMonth> compared) {
        List<CashFlowTotals> others = compared.stream().map(month -> entries.totals(Period.of(month))).toList();
        return new ChangesDto(compared, totals.leftOut() + others.stream().mapToInt(CashFlowTotals::leftOut).sum(),
                SpendingChanges.between(totals, others).stream()
                        .map(change -> categoryMapper.toChange(change.category(), change.amount(), change.usual())).toList());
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

    private static BigDecimal rounded(BigDecimal amount) {
        return amount.setScale(CENTS, RoundingMode.HALF_UP);
    }
}
