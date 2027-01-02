package com.portfolio.service.impl;

import com.portfolio.dto.statement.BillPaymentDto;
import com.portfolio.dto.statement.SearchTextDto;
import com.portfolio.dto.statement.TransactionDto;
import com.portfolio.dto.statement.TransactionFilterDto;
import com.portfolio.dto.statement.TransactionFilterDto.Direction;
import com.portfolio.dto.statement.TransactionPageDto;
import com.portfolio.entity.Category;
import com.portfolio.entity.User;
import com.portfolio.exception.NotFoundException;
import com.portfolio.repository.CategoryRepository;
import com.portfolio.service.impl.ExchangeRateService.Rates;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Searches, filters and sorts the transactions of a user. All of them are loaded for it and compared as the list shows
 * them: a pair decides before the category that is saved, and the database has no rule for accents on both H2 and PostgreSQL.
 */
@Service
@RequiredArgsConstructor
public class TransactionSearchService {

    private static final int PAGE_SIZE = 100;
    private static final int LONGEST_TEXT = 100;
    private static final Pattern ACCENTS = Pattern.compile("\\p{M}");
    /** Those that are letters of their own and not one with an accent. */
    private static final Map<String, String> PLAIN_LETTERS = Map.of("ł", "l", "ø", "o", "đ", "d", "ß", "ss", "æ", "ae", "œ", "oe");
    private static final Pattern SPECIAL_LETTERS = Pattern.compile("[łøđßæœ]");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private final BankTransactionService transactions;
    private final CategoryRepository categories;
    private final ExchangeRateService exchangeRates;
    private final PaidBackService paidBack;

    public TransactionPageDto search(User user, TransactionFilterDto filter, SearchTextDto search, int page) {
        check(filter);
        // not by an annotation, whose exception has the text and is logged
        if (search.text().length() > LONGEST_TEXT) {
            throw refused("The text is too long");
        }
        Predicate<TransactionDto> fitting = isIn(user, filter.category()).and(fits(filter)).and(has(search));
        List<TransactionDto> found = sorted(user, filter.sort(),
                transactions.listed(user, filter.account(), filter.withoutCategory()).stream().filter(fitting).toList());
        long before = (long) page * PAGE_SIZE;
        List<TransactionDto> shown = found.stream().skip(before).limit(PAGE_SIZE).toList();
        return new TransactionPageDto(shown, found.size() > before + PAGE_SIZE, found.size(), paidBack.suggestions(user, shown));
    }

    private static void check(TransactionFilterDto filter) {
        if (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
            throw refused("The first day must not be after the last day");
        }
        if (filter.smallest() != null && filter.largest() != null && filter.smallest().compareTo(filter.largest()) > 0) {
            throw refused("The smallest amount must not be more than the largest one");
        }
    }

    /** @param chosen a category, which has its subcategories too, or a subcategory. Null if everything fits */
    private Predicate<TransactionDto> isIn(User user, Long chosen) {
        if (chosen == null) {
            return one -> true;
        }
        Set<Long> among = categories.findAvailable(user).stream().filter(category -> category.isPartOf(chosen)).map(Category::getId)
                .collect(Collectors.toSet());
        if (among.isEmpty()) {
            throw new NotFoundException("Category not found");
        }
        return one -> one.categoryId() != null && among.contains(one.categoryId());
    }

    private static ResponseStatusException refused(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
    }

    /** Without the category. */
    private static Predicate<TransactionDto> fits(TransactionFilterDto filter) {
        return when(filter.from(), (one, from) -> !one.day().isBefore(from))
                .and(when(filter.to(), (one, to) -> !one.day().isAfter(to)))
                .and(one -> !filter.excluded() || one.excluded())
                .and(when(filter.direction(), (one, direction) -> one.amount().signum() == (direction == Direction.IN ? 1 : -1)))
                .and(when(filter.smallest(), (one, smallest) -> one.amount().abs().compareTo(smallest) >= 0))
                .and(when(filter.largest(), (one, largest) -> one.amount().abs().compareTo(largest) <= 0));
    }

    /** @param choice null if everything fits */
    private static <T> Predicate<TransactionDto> when(T choice, BiPredicate<TransactionDto, T> fits) {
        return one -> choice == null || fits.test(one, choice);
    }

    /** What the list shows of it: who received it or sent it, the pocket, the category or the payment it was paid back for. */
    private static Predicate<TransactionDto> has(SearchTextDto search) {
        if (search.text().isEmpty()) {
            return one -> true;
        }
        String text = simplified(search.text());
        return one -> one.categoryId() != null && search.categories().contains(one.categoryId())
                || namesOf(one).filter(Objects::nonNull).anyMatch(name -> simplified(name).contains(text));
    }

    private static Stream<String> namesOf(TransactionDto one) {
        BillPaymentDto payment = one.paidBackFor();
        Stream<String> own = Stream.of(one.shop(), one.partner(), one.pocket());
        return payment == null ? own : Stream.concat(own, Stream.of(payment.shop(), payment.partner()));
    }

    /** Without accents and capital letters. filter.ts does the same with the names of categories. */
    private static String simplified(String text) {
        String plain = ACCENTS.matcher(Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)).replaceAll("");
        return SPACES.matcher(SPECIAL_LETTERS.matcher(plain).replaceAll(letter -> PLAIN_LETTERS.get(letter.group()))).replaceAll(" ");
    }

    /** @param newestFirst also the order of those with the same amount, so that no page repeats or skips one */
    private List<TransactionDto> sorted(User user, TransactionFilterDto.Sort sort, List<TransactionDto> newestFirst) {
        return switch (sort) {
            case NEWEST -> newestFirst;
            case OLDEST -> {
                List<TransactionDto> oldestFirst = new ArrayList<>(newestFirst);
                Collections.reverse(oldestFirst);
                yield oldestFirst;
            }
            case LARGEST -> byAmount(user, newestFirst, Comparator.reverseOrder());
            case SMALLEST -> byAmount(user, newestFirst, Comparator.naturalOrder());
        };
    }

    private List<TransactionDto> byAmount(User user, List<TransactionDto> newestFirst, Comparator<BigDecimal> order) {
        if (newestFirst.isEmpty()) {
            return newestFirst;
        }
        String main = user.getMainCurrency().name();
        Set<String> currencies = Stream.concat(Stream.of(main), newestFirst.stream().map(TransactionDto::currency)).collect(Collectors.toSet());
        LocalDate first = newestFirst.get(newestFirst.size() - 1).day();
        Rates rates = exchangeRates.between(currencies, first, newestFirst.get(0).day());
        Map<Long, BigDecimal> converted = new HashMap<>();
        newestFirst.forEach(one -> rates.rate(one.currency(), main, one.day())
                .ifPresent(rate -> converted.put(one.id(), one.amount().abs().multiply(rate.rate()))));
        return newestFirst.stream().sorted(Comparator.comparing(one -> converted.get(one.id()), Comparator.nullsLast(order))).toList();
    }
}
