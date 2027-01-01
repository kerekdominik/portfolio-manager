package com.portfolio.service.impl;

import com.portfolio.dto.statement.TransactionDto.Contribution;
import com.portfolio.dto.statement.TransactionDto.MissingSide;
import com.portfolio.dto.statement.TransferPairDto;
import com.portfolio.dto.statement.TransferPairDto.PairType;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.CategoryType;
import com.portfolio.exception.NotFoundException;
import com.portfolio.repository.BankAccountRepository;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.ConfirmedBalanceRepository;
import com.portfolio.repository.StatementImportRepository;
import com.portfolio.service.impl.CashFlowEntries.OtherSide;
import com.portfolio.service.impl.CashFlowEntries.Period;
import com.portfolio.service.impl.DataCoverage.Span;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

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

/** Finds what the cash flow of a period is worked out from. */
@Service
@RequiredArgsConstructor
public class CashFlowSource {

    private static final int FIRST_YEAR = 2000;
    private static final int MONTHS_SHOWN = 6;
    private static final int MONTHS_COMPARED = 3;
    private static final int FULL_MONTHS = 6;

    private final BankAccountRepository accounts;
    private final BankTransactionRepository transactions;
    private final StatementImportRepository imports;
    private final ConfirmedBalanceRepository confirmedBalances;
    private final OwnTransferService ownTransfers;
    private final ExchangeRateService exchangeRates;
    private final Clock clock;

    /**
     * @param from      null, together with to, for the month of the newest data
     * @param accountId null for all personal accounts
     */
    CashFlowData load(User user, LocalDate from, LocalDate to, Long accountId) {
        return load(user, from, to, accountId, false);
    }

    /**
     * @param from      null, together with to, for the month of the newest data
     * @param accountId null for all joint accounts
     * @throws NotFoundException also if there is no joint account
     */
    CashFlowData loadJoint(User user, LocalDate from, LocalDate to, Long accountId) {
        return load(user, from, to, accountId, true);
    }

    private CashFlowData load(User user, LocalDate from, LocalDate to, Long accountId, boolean ofJoint) {
        LocalDate today = LocalDate.now(clock);
        check(from, to, today);
        Map<Boolean, List<BankAccount>> byJoint = accounts.findByUserOrderById(user).stream()
                .collect(Collectors.partitioningBy(BankAccount::isJoint));
        List<BankAccount> ofView = byJoint.get(ofJoint);
        if (ofJoint && ofView.isEmpty()) {
            throw new NotFoundException("Joint account not found");
        }
        List<BankAccount> chosen = accountId == null ? ofView : List.of(ofView.stream()
                .filter(account -> account.getId().equals(accountId)).findFirst()
                .orElseThrow(() -> new NotFoundException("Bank account not found")));
        List<StatementImport> imported = imports.findByUser(user);
        Map<Long, DataCoverage> coverage = coverage(user, imported, ofView);
        Period period = from == null ? newestMonth(chosen, coverage, today) : new Period(from, to);

        List<DataCoverage> data = chosen.stream().map(account -> coverage.get(account.getId())).toList();
        List<YearMonth> shown = monthsShown(period, data);
        List<YearMonth> compared = period.isMonth() ? monthsToCompare(period, data, today) : List.of();
        List<YearMonth> fullMonths = ofJoint || accountId != null ? List.of() : fullMonths(period, data, today);
        return new CashFlowData(today, period, byJoint.get(false), byJoint.get(true), ofJoint, chosen, coverage, shown, compared, fullMonths,
                entries(user, chosen, imported, period.withAll(shown).withAll(compared).withAll(fullMonths)));
    }

    /** How many transactions of the period the user has excluded. Counted as the list shows them, so a move to a pocket is one, also without a fee. */
    int countExcluded(CashFlowData data) {
        Period period = data.period();
        return transactions.countExcluded(data.chosen(), period.from().atStartOfDay(), period.to().plusDays(1).atStartOfDay());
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

    /** The last ones that are over and complete for every account that has data by then. */
    private static List<YearMonth> fullMonths(Period period, List<DataCoverage> data, LocalDate today) {
        LocalDate first = data.stream().map(DataCoverage::from).filter(Objects::nonNull).min(Comparator.naturalOrder()).orElse(null);
        if (first == null) {
            return List.of();
        }
        LocalDate end = period.to().isBefore(today) ? period.to() : today;
        // the month of the day after the end is the first one that is not over
        YearMonth last = YearMonth.from(end.plusDays(1)).minusMonths(1);
        List<YearMonth> newestFirst = Stream.iterate(last, month -> !month.isBefore(YearMonth.from(first)), month -> month.minusMonths(1))
                .filter(month -> DataCoverage.allCover(data, month, today))
                .limit(FULL_MONTHS).toList();
        return newestFirst.stream().sorted().toList();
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
    private Map<Long, DataCoverage> coverage(User user, List<StatementImport> imported, List<BankAccount> ofView) {
        Map<Long, LocalDate> lastDays = new HashMap<>();
        confirmedBalances.findByUser(user).forEach(balance -> lastDays.put(balance.getStatementImport().getId(), balance.getDay()));
        Map<Long, List<Span>> spans = imported.stream().collect(Collectors.groupingBy(
                one -> one.getAccount().getId(), Collectors.mapping(one -> span(one, lastDays.get(one.getId())), Collectors.toList())));
        return ofView.stream().map(BankAccount::getId)
                .collect(Collectors.toMap(id -> id, id -> new DataCoverage(spans.getOrDefault(id, List.of()))));
    }

    private static Span span(StatementImport statementImport, LocalDate lastDay) {
        LocalDate lastRow = statementImport.getLastDay();
        return new Span(statementImport.getFirstDay(), lastDay == null || lastDay.isBefore(lastRow) ? lastRow : lastDay);
    }

    private CashFlowEntries entries(User user, List<BankAccount> chosen, List<StatementImport> imported, Period period) {
        List<BankTransaction> found = transactions.findCompletedBetween(chosen, period.from().atStartOfDay(),
                period.to().plusDays(1).atStartOfDay());
        String main = user.getMainCurrency().name();
        Set<String> currencies = Stream.concat(Stream.of(main), chosen.stream().map(BankAccount::getCurrency)).collect(Collectors.toSet());
        Meanings meanings = meanings(user, found, imported);
        return new CashFlowEntries(found, meanings.categories(), meanings.contributions(), meanings.otherSides(),
                exchangeRates.between(currencies, period.from(), period.to()), main);
    }

    /**
     * What transactions count as, by their ids. One without a category is in none.
     *
     * @param otherSides of the own transfers
     */
    private record Meanings(Map<Long, Category> categories, Map<Long, Contribution> contributions, Map<Long, OtherSide> otherSides) {
    }

    private Meanings meanings(User user, List<BankTransaction> found, List<StatementImport> imported) {
        Map<Long, OtherSide> otherSides = new HashMap<>();
        Map<Long, Category> categories = new HashMap<>();
        Map<Long, Contribution> contributions = new HashMap<>();
        Map<Long, TransferPairDto> pairs = ownTransfers.pairsOf(user);
        Set<Long> moves = moves(found);
        SplitBills bills = SplitBills.of(transactions.findPaidBack(user));
        Map<PairType, Category> ofPairs = new EnumMap<>(PairType.class);
        for (BankTransaction transaction : found) {
            TransferPairDto pair = pairs.get(transaction.getId());
            PairType type = moves.contains(transaction.getId()) ? PairType.OWN_TRANSFER : typeOf(pair);
            BankTransaction counted = bills.countsAs(transaction);
            Contribution contribution = JointContributions.of(counted, type);
            if (contribution != Contribution.NONE) {
                contributions.put(transaction.getId(), contribution);
                continue;
            }
            Category category = type == null ? counted.getCategory()
                    : ofPairs.computeIfAbsent(type, ownTransfers::categoryOf);
            if (category != null) {
                categories.put(transaction.getId(), category);
            }
            if (pair != null && type == PairType.OWN_TRANSFER) {
                otherSides.put(transaction.getId(), new OtherSide(pair.day(), false));
            } else if (type == null && isOwnTransfer(transaction)) {
                otherSides.put(transaction.getId(),
                        new OtherSide(null, OwnTransferService.missingSide(transaction, imported) == MissingSide.OUTSIDE));
            }
        }
        return new Meanings(categories, contributions, otherSides);
    }

    /** By its own category also when it is linked to a payment, because the net worth does not depend on links. */
    private static boolean isOwnTransfer(BankTransaction transaction) {
        return transaction.getCategory() != null && transaction.getCategory().getType() == CategoryType.TRANSFER;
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
}
