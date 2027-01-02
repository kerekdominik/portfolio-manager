package com.portfolio.service.impl;

import com.portfolio.dto.statement.SearchTextDto;
import com.portfolio.dto.statement.TransactionDto;
import com.portfolio.dto.statement.TransactionFilterDto;
import com.portfolio.dto.statement.TransactionFilterDto.Sort;
import com.portfolio.dto.statement.TransactionPageDto;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.Bank;
import com.portfolio.entity.enums.CategoryType;
import com.portfolio.entity.enums.MainCurrency;
import com.portfolio.exception.NotFoundException;
import com.portfolio.mapper.BankMapper;
import com.portfolio.mapper.BankMapper.CategoryOfTransaction;
import com.portfolio.repository.CategoryRepository;
import com.portfolio.service.impl.ExchangeRateService.DayRate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransactionSearchServiceTest {

    private static final BankMapper MAPPER = Mappers.getMapper(BankMapper.class);
    private static final LocalDate LAST_DAY = LocalDate.of(2026, 12, 20);

    @Mock
    private BankTransactionService transactions;
    @Mock
    private CategoryRepository categories;
    @Mock
    private ExchangeRateService exchangeRates;
    @Mock
    private PaidBackService paidBack;

    private final User user = User.builder().id(1).mainCurrency(MainCurrency.HUF).build();
    private TransactionSearchService service;
    private long lastId;

    @BeforeEach
    void setUp() {
        service = new TransactionSearchService(transactions, categories, exchangeRates, paidBack);
        // a euro is worth 400 from 10 December on
        lenient().when(exchangeRates.between(any(), any(), any())).thenReturn((from, to, day) -> from.equals(to)
                ? Optional.of(new DayRate(BigDecimal.ONE, day))
                : Optional.of(new DayRate(new BigDecimal("400"), day)).filter(rate -> day.getDayOfMonth() >= 10));
    }

    /** Each one is a day older than the one before. */
    private TransactionDto transaction(String shop, String amount, String currency) {
        return MAPPER.toDto(bankTransaction(shop, amount, currency), null, null, null, null, null);
    }

    private BankTransaction bankTransaction(String shop, String amount, String currency) {
        BankAccount account = new BankAccount(user, Bank.REVOLUT, currency, currency, false);
        LocalDate day = LAST_DAY.minusDays(lastId);
        BankTransaction transaction = new BankTransaction(new StatementImport(account, Instant.EPOCH, day, day, 1), "fingerprint");
        transaction.setId(++lastId);
        transaction.setShop(shop);
        transaction.setAmount(new BigDecimal(amount));
        transaction.setStartedAt(day.atStartOfDay());
        transaction.setCompletedAt(day.atStartOfDay());
        return transaction;
    }

    private void saved(List<TransactionDto> newestFirst) {
        when(transactions.listed(user, null, false)).thenReturn(newestFirst);
    }

    private static TransactionFilterDto by(Sort sort) {
        return new TransactionFilterDto(null, null, null, null, null, null, null, null, null, sort);
    }

    private List<String> shops(Sort sort) {
        return service.search(user, by(sort), SearchTextDto.NONE, 0).transactions().stream().map(TransactionDto::shop).toList();
    }

    @Test
    void amountsAreComparedInTheMainCurrencyAndThoseWithoutARateComeLast() {
        List<TransactionDto> saved = new ArrayList<>(List.of(transaction("small", "-100", "HUF"), transaction("euros", "-2.5", "EUR"),
                transaction("same", "1000", "HUF"), transaction("large", "-5000", "HUF")));
        lastId = 15;
        saved.addAll(List.of(transaction("unknown", "-9000", "EUR"), transaction("older unknown", "1", "EUR")));
        saved(saved);

        assertEquals(List.of("large", "euros", "same", "small", "unknown", "older unknown"), shops(Sort.LARGEST));
        assertEquals(List.of("small", "euros", "same", "large", "unknown", "older unknown"), shops(Sort.SMALLEST));
        verify(exchangeRates, times(2)).between(Set.of("HUF", "EUR"), LAST_DAY.minusDays(16), LAST_DAY);
    }

    @Test
    void noRatesAreLoadedToSortByDate() {
        saved(List.of(transaction("newer", "-1", "EUR"), transaction("older", "-2", "HUF")));

        assertEquals(List.of("newer", "older"), shops(Sort.NEWEST));
        assertEquals(List.of("older", "newer"), shops(Sort.OLDEST));
        verifyNoInteractions(exchangeRates);
    }

    @Test
    void aPageIsPartOfWhatWasFound() {
        saved(IntStream.range(0, 200).mapToObj(number -> transaction("shop " + number, "-1", "HUF")).toList());

        TransactionPageDto second = service.search(user, by(null), SearchTextDto.NONE, 1);

        assertEquals("shop 100", second.transactions().get(0).shop());
        assertEquals(100, second.transactions().size());
        assertEquals(200, second.found());
        assertFalse(second.more());
        assertTrue(service.search(user, by(null), SearchTextDto.NONE, 0).more());
        assertEquals(0, service.search(user, by(null), SearchTextDto.NONE, Integer.MAX_VALUE).transactions().size());
    }

    @Test
    void aTextThatIsTooLongIsRefusedWithoutRepeatingIt() {
        TransactionFilterDto all = by(null);
        SearchTextDto tooLong = new SearchTextDto("x".repeat(101), null);

        ResponseStatusException refused = assertThrows(ResponseStatusException.class, () -> service.search(user, all, tooLong, 0));

        assertFalse(refused.getMessage().contains("xx"));
        assertEquals("SearchTextDto", tooLong.toString());
    }

    @Test
    void aCategoryOfSomeoneElseIsNotFound() {
        when(categories.findAvailable(user)).thenReturn(List.of(category(6, null)));
        TransactionFilterDto filter = new TransactionFilterDto(null, null, null, null, 7L, null, null, null, null, null);

        assertThrows(NotFoundException.class, () -> service.search(user, filter, SearchTextDto.NONE, 0));
    }

    private Category category(long id, Category parent) {
        Category category = new Category(user, "Category " + id, CategoryType.SPENDING, false);
        category.setId(id);
        category.setParent(parent);
        return category;
    }

    private TransactionDto inCategory(String shop, long categoryId) {
        BankTransaction transaction = bankTransaction(shop, "-1", "HUF");
        return MAPPER.toDto(transaction, null, new CategoryOfTransaction(categoryId, null, null, false, null), null, null, null);
    }

    private List<String> shopsOf(long categoryId) {
        TransactionFilterDto filter = new TransactionFilterDto(null, null, null, null, categoryId, null, null, null, null, null);
        return service.search(user, filter, SearchTextDto.NONE, 0).transactions().stream().map(TransactionDto::shop).toList();
    }

    @Test
    void aCategoryFindsThoseOfItsSubcategoriesToo() {
        Category car = category(5, null);
        when(categories.findAvailable(user)).thenReturn(List.of(car, category(6, car), category(7, car), category(8, null)));
        saved(List.of(inCategory("car", 5), inCategory("fuel", 6), inCategory("service", 7), inCategory("pets", 8), transaction("none", "-1", "HUF")));

        assertEquals(List.of("car", "fuel", "service"), shopsOf(5));
        assertEquals(List.of("fuel"), shopsOf(6));
        assertEquals(List.of("pets"), shopsOf(8));
    }
}
