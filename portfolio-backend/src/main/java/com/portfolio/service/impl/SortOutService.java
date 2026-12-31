package com.portfolio.service.impl;

import com.portfolio.dto.category.SortOutDto;
import com.portfolio.dto.category.SortedOutDto;
import com.portfolio.dto.category.SortedOutDto.RememberedBeforeDto;
import com.portfolio.dto.category.SortedOutDto.TransactionBeforeDto;
import com.portfolio.dto.category.UncategorisedDto;
import com.portfolio.dto.category.UncategorisedDto.LineDto;
import com.portfolio.dto.category.UncategorisedDto.LineTransactionDto;
import com.portfolio.dto.category.UncategorisedDto.TotalDto;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.RememberedBy;
import com.portfolio.exception.ConflictException;
import com.portfolio.exception.InvalidStatementException;
import com.portfolio.exception.NotFoundException;
import com.portfolio.repository.BankAccountRepository;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.UserRepository;
import com.portfolio.service.impl.ExchangeRateService.DayRate;
import com.portfolio.service.impl.ExchangeRateService.Rates;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Lets a user categorise by shop, partner and kind what has no category yet. */
@Service
@RequiredArgsConstructor
public class SortOutService {

    private static final int CENTS = 2;
    /** No transaction is outside these days, and the database can store them. */
    private static final LocalDate FIRST_DAY = LocalDate.of(1900, 1, 1);
    private static final LocalDate LAST_DAY = LocalDate.of(2999, 12, 31);

    private final UserRepository users;
    private final BankAccountRepository accounts;
    private final BankTransactionRepository transactions;
    private final CategoryService categories;
    private final CategoryRuleService rules;
    private final ExchangeRateService exchangeRates;

    /**
     * @param from      null for all days before
     * @param to        null for all days after
     * @param accountId null for all personal accounts
     */
    public UncategorisedDto uncategorised(User user, LocalDate from, LocalDate to, Long accountId) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new InvalidStatementException("The first day must not be after the last day");
        }
        List<BankAccount> personal = accounts.findByUserOrderById(user).stream().filter(account -> !account.isJoint()).toList();
        List<BankAccount> chosen = accountId == null ? personal : List.of(personal.stream()
                .filter(account -> account.getId().equals(accountId)).findFirst()
                .orElseThrow(() -> new NotFoundException("Bank account not found")));
        List<BankTransaction> found = withoutCategory(chosen, from == null ? FIRST_DAY : from, to == null ? LAST_DAY : to);
        if (found.isEmpty()) {
            return new UncategorisedDto(List.of(), 0);
        }
        Set<CategoryKey> decidedEachTime = rules.decidedEachTime(user);
        Map<CategoryKey, List<BankTransaction>> byKey = new LinkedHashMap<>();
        for (BankTransaction transaction : found) {
            CategoryKey key = CategoryKey.of(transaction);
            if (key != null && !decidedEachTime.contains(key)) {
                byKey.computeIfAbsent(key, added -> new ArrayList<>()).add(transaction);
            }
        }
        Function<BankTransaction, Optional<BigDecimal>> converted = converter(user, found);
        // the sort keeps the order of those with as many, so the newest is first
        List<LineDto> lines = byKey.entrySet().stream().map(line -> toDto(line.getKey(), line.getValue(), converted))
                .sorted(Comparator.comparing((LineDto line) -> line.transactions().size()).reversed()).toList();
        return new UncategorisedDto(lines, found.size() - byKey.values().stream().mapToInt(List::size).sum());
    }

    private List<BankTransaction> withoutCategory(List<BankAccount> among, LocalDate from, LocalDate to) {
        LocalDate first = from.isBefore(FIRST_DAY) ? FIRST_DAY : from;
        LocalDate last = to.isAfter(LAST_DAY) ? LAST_DAY : to;
        return transactions.findWithoutCategory(among, first.atStartOfDay(), last.plusDays(1).atStartOfDay());
    }

    /** @param found not empty, the newest first */
    private Function<BankTransaction, Optional<BigDecimal>> converter(User user, List<BankTransaction> found) {
        String main = user.getMainCurrency().name();
        Set<String> currencies = Stream.concat(Stream.of(main), found.stream().map(SortOutService::currency)).collect(Collectors.toSet());
        Rates rates = exchangeRates.between(currencies, day(found.get(found.size() - 1)), day(found.get(0)));
        return transaction -> rates.rate(currency(transaction), main, day(transaction)).map(DayRate::rate)
                .map(rate -> transaction.getAmount().multiply(rate));
    }

    private static LineDto toDto(CategoryKey key, List<BankTransaction> same, Function<BankTransaction, Optional<BigDecimal>> converter) {
        BankTransaction newest = same.get(0);
        Map<String, BigDecimal> totals = same.stream().collect(Collectors.groupingBy(SortOutService::currency, TreeMap::new,
                Collectors.reducing(BigDecimal.ZERO, BankTransaction::getAmount, BigDecimal::add)));
        List<Optional<BigDecimal>> converted = same.stream().map(converter).toList();
        BigDecimal total = converted.stream().allMatch(Optional::isPresent)
                ? converted.stream().flatMap(Optional::stream).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(CENTS, RoundingMode.HALF_UP)
                : null;
        return new LineDto(newest.getId(), key.by(), key.by() == RememberedBy.SHOP ? newest.getShop() : null, newest.getKind(), day(newest),
                totals.entrySet().stream().map(one -> new TotalDto(one.getKey(), one.getValue())).toList(), total,
                same.stream().map(one -> new LineTransactionDto(one.getId(), day(one), one.getAmount(), currency(one),
                        one.getAccount().getName())).toList());
    }

    private static LocalDate day(BankTransaction transaction) {
        return transaction.getCompletedAt().toLocalDate();
    }

    private static String currency(BankTransaction transaction) {
        return transaction.getAccount().getCurrency();
    }

    /**
     * What already has a category keeps it.
     *
     * @return what was there before, to undo it
     */
    @Transactional
    public SortedOutDto choose(User user, SortOutDto request) {
        users.lock(user.getId());
        boolean onlyThese = Boolean.TRUE.equals(request.onlyThese());
        boolean decideEachTime = Boolean.TRUE.equals(request.decideEachTime());
        if (onlyThese && decideEachTime) {
            throw new InvalidStatementException("Choose a category for a single transaction");
        }
        CategoryChoice choice = decideEachTime ? CategoryChoice.NONE : categories.choice(user, request.categoryId(), request.investedIn());
        // also those of joint accounts, because the choice counts for the shop or partner everywhere
        List<BankTransaction> open = withoutCategory(accounts.findByUserOrderById(user), FIRST_DAY, LAST_DAY);
        List<BankTransaction> chosen = chosen(open, request.transactionIds());
        if (onlyThese) {
            return new SortedOutDto(give(chosen, choice), List.of());
        }
        Map<CategoryKey, BankTransaction> lines = new LinkedHashMap<>();
        for (BankTransaction transaction : chosen) {
            CategoryKey key = CategoryKey.of(transaction);
            if (key == null) {
                throw new InvalidStatementException("Nothing tells which other transactions are the same");
            }
            lines.putIfAbsent(key, transaction);
        }
        Map<CategoryKey, CategoryChoice> before = rules.rules(user);
        List<RememberedBeforeDto> remembered = lines.entrySet().stream()
                .map(line -> toDto(line.getValue(), before.get(line.getKey()))).toList();
        lines.keySet().forEach(key -> rules.save(user, key, choice));
        List<BankTransaction> same = decideEachTime ? List.of()
                : open.stream().filter(transaction -> lines.containsKey(CategoryKey.of(transaction))).toList();
        return new SortedOutDto(give(same, choice), remembered);
    }

    private static List<BankTransaction> chosen(List<BankTransaction> open, List<Long> ids) {
        Set<Long> wanted = new HashSet<>(ids);
        List<BankTransaction> chosen = open.stream().filter(transaction -> wanted.contains(transaction.getId())).toList();
        if (chosen.size() < wanted.size()) {
            throw new ConflictException("Some of these transactions have a category by now");
        }
        return chosen;
    }

    private static List<TransactionBeforeDto> give(List<BankTransaction> chosen, CategoryChoice choice) {
        return chosen.stream().map(transaction -> {
            Category before = transaction.getCategory();
            CategoryRuleService.give(transaction, choice);
            return new TransactionBeforeDto(transaction.getId(), before == null ? null : before.getId());
        }).toList();
    }

    /** @param remembered null if nothing was */
    private static RememberedBeforeDto toDto(BankTransaction transaction, CategoryChoice remembered) {
        if (remembered == null) {
            return new RememberedBeforeDto(transaction.getId(), null, null, false);
        }
        Category category = remembered.category();
        return new RememberedBeforeDto(transaction.getId(), category == null ? null : category.getId(), remembered.investedIn(), category == null);
    }

    /** What was deleted since then stays deleted. */
    @Transactional
    public void undo(User user, SortedOutDto before) {
        users.lock(user.getId());
        Set<Long> ids = Stream.concat(before.transactions().stream().map(TransactionBeforeDto::id),
                before.remembered().stream().map(RememberedBeforeDto::transactionId)).collect(Collectors.toSet());
        Map<Long, BankTransaction> found = ids.isEmpty() ? Map.of() : transactions.findByIdsAndUser(ids, user).stream()
                .collect(Collectors.toMap(BankTransaction::getId, Function.identity()));
        for (TransactionBeforeDto one : before.transactions()) {
            BankTransaction transaction = found.get(one.id());
            if (transaction != null) {
                CategoryRuleService.give(transaction, new CategoryChoice(category(user, one.categoryId()), null));
            }
        }
        for (RememberedBeforeDto one : before.remembered()) {
            CategoryKey key = found.containsKey(one.transactionId()) ? CategoryKey.of(found.get(one.transactionId())) : null;
            if (key == null) {
                continue;
            }
            if (one.categoryId() == null && !Boolean.TRUE.equals(one.decideEachTime())) {
                rules.forget(user, key);
            } else {
                rules.save(user, key, new CategoryChoice(category(user, one.categoryId()), one.investedIn()));
            }
        }
    }

    private Category category(User user, Long id) {
        return id == null ? null : categories.available(user, id);
    }
}
