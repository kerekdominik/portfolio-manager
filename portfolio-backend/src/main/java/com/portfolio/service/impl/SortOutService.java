package com.portfolio.service.impl;

import com.portfolio.dto.category.SortOutDto;
import com.portfolio.dto.category.SortedOutDto;
import com.portfolio.dto.category.SortedOutDto.RememberedBeforeDto;
import com.portfolio.dto.category.UncategorisedDto;
import com.portfolio.dto.category.UncategorisedDto.LineDto;
import com.portfolio.dto.category.UncategorisedDto.TotalDto;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.RememberedBy;
import com.portfolio.exception.ConflictException;
import com.portfolio.exception.InvalidStatementException;
import com.portfolio.exception.NotFoundException;
import com.portfolio.mapper.BankMapper;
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
import java.util.Objects;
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
    private final CategorySuggestionService suggestions;
    private final ExchangeRateService exchangeRates;
    private final BankMapper mapper;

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
        List<BankTransaction> found = withoutCategory(chosen, from == null ? FIRST_DAY : from, to == null ? LAST_DAY : to)
                .stream().filter(transaction -> !transaction.isExcluded()).toList();
        if (found.isEmpty()) {
            return new UncategorisedDto(List.of(), 0);
        }
        Map<CategoryKey, CategoryChoice> remembered = rules.rules(user);
        Map<CategoryKey, List<BankTransaction>> byKey = new LinkedHashMap<>();
        for (BankTransaction transaction : found) {
            CategoryKey key = CategoryKey.of(transaction);
            if (key != null && !CategoryChoice.NONE.equals(remembered.get(key))) {
                byKey.computeIfAbsent(key, added -> new ArrayList<>()).add(transaction);
            }
        }
        Function<BankTransaction, Optional<BigDecimal>> converted = converter(user, found);
        Map<CategoryKey, Category> suggested = suggestions.suggest(byKey.keySet(), remembered.keySet());
        // the sort keeps the order of those with as many, so the newest is first
        List<LineDto> lines = byKey.entrySet().stream().map(line -> toDto(line.getKey(), line.getValue(), converted, suggested.get(line.getKey())))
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

    /** @param suggested null if there is no suggestion */
    private LineDto toDto(CategoryKey key, List<BankTransaction> same, Function<BankTransaction, Optional<BigDecimal>> converter,
                          Category suggested) {
        BankTransaction newest = same.get(0);
        Map<String, BigDecimal> totals = same.stream().collect(Collectors.groupingBy(SortOutService::currency, TreeMap::new,
                Collectors.reducing(BigDecimal.ZERO, BankTransaction::getAmount, BigDecimal::add)));
        List<Optional<BigDecimal>> converted = same.stream().map(converter).toList();
        BigDecimal total = converted.stream().allMatch(Optional::isPresent)
                ? converted.stream().flatMap(Optional::stream).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(CENTS, RoundingMode.HALF_UP)
                : null;
        return new LineDto(newest.getId(), key.by(), key.by() == RememberedBy.SHOP ? newest.getShop() : null,
                same.stream().map(BankTransaction::getPartnerName).filter(Objects::nonNull).findFirst().orElse(null), newest.getKind(), day(newest),
                totals.entrySet().stream().map(one -> new TotalDto(one.getKey(), one.getValue())).toList(), total,
                same.stream().map(mapper::toLineTransaction).toList(), suggested == null ? null : suggested.getId());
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
        List<BankTransaction> open = withoutCategory(user);
        List<BankTransaction> chosen = chosen(open, request.transactionIds());
        if (onlyThese) {
            return new SortedOutDto(give(chosen, transaction -> choice), List.of());
        }
        Map<CategoryKey, BankTransaction> lines = lines(chosen);
        return remember(user, open, lines, rules.rules(user), lines.keySet().stream().collect(Collectors.toMap(Function.identity(), key -> choice)));
    }

    /**
     * Gives each line the category suggested for it. Nothing is changed if one of them has none any more, for example
     * because the user has decided something else for the shop since.
     *
     * @return what was there before, to undo it
     */
    @Transactional
    public SortedOutDto confirmSuggestions(User user, List<Long> transactionIds) {
        users.lock(user.getId());
        List<BankTransaction> open = withoutCategory(user);
        Map<CategoryKey, BankTransaction> lines = lines(chosen(open, transactionIds));
        Map<CategoryKey, CategoryChoice> before = rules.rules(user);
        Map<CategoryKey, Category> suggested = suggestions.suggest(lines.keySet(), before.keySet());
        if (suggested.size() < lines.size()) {
            throw new ConflictException("Some of these transactions have no suggestion any more");
        }
        return remember(user, open, lines, before, suggested.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, line -> new CategoryChoice(line.getValue(), null))));
    }

    /** Also those of joint accounts, because a choice counts for the shop or partner everywhere, and those excluded, which can be included again. */
    private List<BankTransaction> withoutCategory(User user) {
        return withoutCategory(accounts.findByUserOrderById(user), FIRST_DAY, LAST_DAY);
    }

    /**
     * @param open    all transactions without a category
     * @param before  what is remembered so far
     * @param choices for each of the lines
     */
    private SortedOutDto remember(User user, List<BankTransaction> open, Map<CategoryKey, BankTransaction> lines,
                                  Map<CategoryKey, CategoryChoice> before, Map<CategoryKey, CategoryChoice> choices) {
        List<RememberedBeforeDto> remembered = lines.entrySet().stream()
                .map(line -> toDto(line.getValue(), before.get(line.getKey()))).toList();
        choices.forEach((key, choice) -> rules.save(user, key, choice));
        Function<BankTransaction, CategoryChoice> choiceOf = transaction -> choices.getOrDefault(CategoryKey.of(transaction), CategoryChoice.NONE);
        List<BankTransaction> same = open.stream().filter(transaction -> choiceOf.apply(transaction).category() != null).toList();
        return new SortedOutDto(give(same, choiceOf), remembered);
    }

    /** @return one of the transactions of each line */
    private static Map<CategoryKey, BankTransaction> lines(List<BankTransaction> chosen) {
        Map<CategoryKey, BankTransaction> lines = new LinkedHashMap<>();
        for (BankTransaction transaction : chosen) {
            CategoryKey key = CategoryKey.of(transaction);
            if (key == null) {
                throw new InvalidStatementException("Nothing tells which other transactions are the same");
            }
            lines.putIfAbsent(key, transaction);
        }
        return lines;
    }

    private static List<BankTransaction> chosen(List<BankTransaction> open, List<Long> ids) {
        Set<Long> wanted = new HashSet<>(ids);
        List<BankTransaction> chosen = open.stream().filter(transaction -> wanted.contains(transaction.getId())).toList();
        if (chosen.size() < wanted.size()) {
            throw new ConflictException("Some of these transactions have a category by now");
        }
        return chosen;
    }

    /** @return their ids */
    private static List<Long> give(List<BankTransaction> chosen, Function<BankTransaction, CategoryChoice> choice) {
        chosen.forEach(transaction -> CategoryRuleService.give(transaction, choice.apply(transaction)));
        return chosen.stream().map(BankTransaction::getId).toList();
    }

    /** @param remembered null if nothing was */
    private static RememberedBeforeDto toDto(BankTransaction transaction, CategoryChoice remembered) {
        if (remembered == null) {
            return new RememberedBeforeDto(transaction.getId(), null, null, false);
        }
        Category category = remembered.category();
        return new RememberedBeforeDto(transaction.getId(), category == null ? null : category.getId(), remembered.investedIn(), category == null);
    }

    /** What was deleted since then stays deleted, and nothing is remembered for a category that was. */
    @Transactional
    public void undo(User user, SortedOutDto before) {
        users.lock(user.getId());
        Set<Long> ids = Stream.concat(before.transactionIds().stream(), before.remembered().stream().map(RememberedBeforeDto::transactionId))
                .collect(Collectors.toSet());
        Map<Long, BankTransaction> found = ids.isEmpty() ? Map.of() : transactions.findByIdsAndUser(ids, user).stream()
                .collect(Collectors.toMap(BankTransaction::getId, Function.identity()));
        before.transactionIds().stream().filter(found::containsKey).forEach(id -> CategoryRuleService.give(found.get(id), CategoryChoice.NONE));
        for (RememberedBeforeDto one : before.remembered()) {
            CategoryKey key = found.containsKey(one.transactionId()) ? CategoryKey.of(found.get(one.transactionId())) : null;
            if (key != null) {
                remembered(user, one).ifPresentOrElse(choice -> rules.save(user, key, choice), () -> rules.forget(user, key));
            }
        }
    }

    private Optional<CategoryChoice> remembered(User user, RememberedBeforeDto before) {
        if (before.categoryId() == null) {
            return Boolean.TRUE.equals(before.decideEachTime()) ? Optional.of(CategoryChoice.NONE) : Optional.empty();
        }
        return categories.find(user, before.categoryId()).map(category -> CategoryChoice.before(category, before.investedIn()));
    }
}
