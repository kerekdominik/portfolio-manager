package com.portfolio.service.impl;

import com.portfolio.dto.CashFlowDto.CategoryAmountDto;
import com.portfolio.dto.CashFlowDto.CategoryChangeDto;
import com.portfolio.dto.CashFlowDto.SubcategoryAmountDto;
import com.portfolio.dto.CategoryPaymentsDto;
import com.portfolio.dto.CategoryPaymentsDto.IncompleteAccountDto;
import com.portfolio.dto.CategoryPaymentsDto.UsualDto;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.Bank;
import com.portfolio.entity.enums.MainCurrency;
import com.portfolio.entity.enums.StandardCategory;
import com.portfolio.entity.enums.TransactionKind;
import com.portfolio.exception.NotFoundException;
import com.portfolio.mapper.BankMapper;
import com.portfolio.mapper.CategoryMapper;
import com.portfolio.repository.BankAccountRepository;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.CategoryRepository;
import com.portfolio.repository.ConfirmedBalanceRepository;
import com.portfolio.repository.StatementImportRepository;
import com.portfolio.service.impl.ExchangeRateService.DayRate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CategoryPaymentsServiceTest {

    private static final LocalDate FIRST = LocalDate.of(2026, 11, 1);
    private static final LocalDate LAST = LocalDate.of(2026, 11, 30);
    private static final BankMapper BANK_MAPPER = Mappers.getMapper(BankMapper.class);
    private static final CategoryMapper CATEGORY_MAPPER = Mappers.getMapper(CategoryMapper.class);

    @Mock
    private BankAccountRepository accounts;
    @Mock
    private BankTransactionRepository transactions;
    @Mock
    private StatementImportRepository imports;
    @Mock
    private ConfirmedBalanceRepository confirmedBalances;
    @Mock
    private CategoryRepository categories;
    @Mock
    private OwnTransferService ownTransfers;
    @Mock
    private ExchangeRateService exchangeRates;
    @Mock
    private BankTransactionService bankTransactions;

    private final User user = User.builder().id(1).build();
    private final BankAccount everyday = account(1, "HUF");
    private final BankAccount euros = account(2, "EUR");
    private final Category salary = category(10, StandardCategory.SALARY);
    private final Category groceries = category(11, StandardCategory.GROCERIES);
    private final Category health = category(12, StandardCategory.HEALTH);
    private CashFlowSource source;
    private CategoryPaymentsService service;
    private long lastId;

    private BankAccount account(long id, String currency) {
        BankAccount account = new BankAccount(user, Bank.REVOLUT, currency, "Account " + id, false);
        ReflectionTestUtils.setField(account, "id", id);
        return account;
    }

    private Category category(long id, StandardCategory standard) {
        Category category = new Category(standard);
        category.setId(id);
        return category;
    }

    private BankTransaction transaction(BankAccount account, String day, String amount, Category category) {
        BankTransaction transaction = new BankTransaction(statement(account, day, day), "fingerprint");
        transaction.setId(++lastId);
        transaction.setCompletedAt(LocalDate.parse(day).atTime(12, 0));
        transaction.setAmount(new BigDecimal(amount));
        transaction.setFee(BigDecimal.ZERO);
        transaction.setCategory(category);
        return transaction;
    }

    private static StatementImport statement(BankAccount account, String first, String last) {
        return new StatementImport(account, Instant.EPOCH, LocalDate.parse(first), LocalDate.parse(last), 1);
    }

    @BeforeEach
    void setUp() {
        user.setMainCurrency(MainCurrency.HUF);
        source = new CashFlowSource(accounts, transactions, imports, confirmedBalances, ownTransfers, exchangeRates,
                Clock.fixed(Instant.parse("2026-12-15T12:00:00Z"), ZoneOffset.UTC));
        service = new CategoryPaymentsService(source, categories, bankTransactions, CATEGORY_MAPPER);
        lenient().when(accounts.findByUserOrderById(user)).thenReturn(List.of(everyday, euros));
        lenient().when(imports.findByUser(user)).thenReturn(List.of(statement(everyday, "2026-09-01", "2026-12-14")));
        List.of(salary, groceries, health).forEach(category ->
                lenient().when(categories.findAvailable(category.getId(), user)).thenReturn(Optional.of(category)));
        lenient().when(exchangeRates.between(any(), any(), any())).thenReturn((from, to, day) -> from.equals(to)
                ? Optional.of(new DayRate(BigDecimal.ONE, day))
                : Optional.of(new DayRate(new BigDecimal("0.401"), day)).filter(rate -> day.getDayOfMonth() != 9));
        lenient().when(bankTransactions.listed(any(), any())).thenAnswer(call -> call.<List<BankTransaction>>getArgument(1).stream()
                .map(transaction -> new ListedTransaction(transaction, BANK_MAPPER.toDto(transaction, null, null, null, null, null))).toList());
    }

    private void found(BankTransaction... all) {
        lenient().when(transactions.findCompletedBetween(any(), any(), any())).thenReturn(Arrays.asList(all));
    }

    private CategoryPaymentsDto november(Category category) {
        return service.payments(user, category.getId(), FIRST, LAST, null, 0);
    }

    private static List<YearMonth> months(String... months) {
        return Arrays.stream(months).map(YearMonth::parse).toList();
    }

    @Test
    void testRoundsOnlyTheSumOfThePayments() {
        found(transaction(euros, "2026-11-02", "-1", groceries), transaction(euros, "2026-11-03", "-1", groceries),
                transaction(euros, "2026-11-04", "-1.99", groceries));

        CategoryPaymentsDto payments = november(groceries);

        assertEquals(new BigDecimal("1.60"), payments.category().amount());
        assertEquals(new BigDecimal("-0.80"), payments.payments().get(0).converted());
    }

    @Test
    void testComparesWithTheSameAverageAsWhatChanged() {
        found(transaction(everyday, "2026-09-05", "-100", groceries), transaction(everyday, "2026-10-05", "-201", groceries),
                transaction(everyday, "2026-10-06", "50", groceries), transaction(everyday, "2026-11-05", "-300", groceries),
                transaction(everyday, "2026-11-06", "-7", health));

        CategoryPaymentsDto payments = november(groceries);

        assertEquals(new UsualDto(months("2026-09", "2026-10"), new BigDecimal("125.50")), payments.usual());
        CategoryChangeDto change = new CashFlowService(source, mock(NetWorthService.class), CATEGORY_MAPPER, BANK_MAPPER).cashFlow(user, FIRST, LAST, null)
                .changes().categories().get(0);
        assertEquals(groceries.getId(), change.id());
        assertEquals(change.usual(), payments.usual().amount());
        assertEquals(change.amount(), payments.category().amount());
    }

    @Test
    void testAnExcludedPaymentIsNeitherInWhatChangedNorInTheAverage() {
        BankTransaction before = transaction(everyday, "2026-10-06", "-5000", groceries);
        BankTransaction now = transaction(everyday, "2026-11-06", "-7000", groceries);
        before.setExcluded(true);
        now.setExcluded(true);
        found(transaction(everyday, "2026-09-05", "-100", groceries), transaction(everyday, "2026-10-05", "-200", groceries), before,
                transaction(everyday, "2026-11-05", "-300", groceries), now);

        CategoryPaymentsDto payments = november(groceries);

        assertEquals(new UsualDto(months("2026-09", "2026-10"), new BigDecimal("150.00")), payments.usual());
        assertEquals(new BigDecimal("300.00"), payments.category().amount());
        CategoryChangeDto change = new CashFlowService(source, mock(NetWorthService.class), CATEGORY_MAPPER, BANK_MAPPER).cashFlow(user, FIRST, LAST, null)
                .changes().categories().get(0);
        assertEquals(new BigDecimal("300.00"), change.amount());
        assertEquals(new BigDecimal("150.00"), change.usual());
    }

    @Test
    void testComparesOnlyOneMonthAndOnlyWithCompleteOnes() {
        found(transaction(everyday, "2026-11-05", "-300", groceries));

        assertNull(service.payments(user, 11, FIRST, LAST.minusDays(1), null, 0).usual());
        assertNull(service.payments(user, 11, FIRST.minusMonths(1), LAST, null, 0).usual());

        when(imports.findByUser(user)).thenReturn(List.of(statement(everyday, "2026-11-01", "2026-12-14")));
        assertNull(november(groceries).usual());
    }

    @Test
    void testShowsTheLastMonthsAndWhichAreNotComplete() {
        when(imports.findByUser(user)).thenReturn(List.of(statement(everyday, "2026-09-01", "2026-11-20")));
        found(transaction(everyday, "2026-09-05", "1000", salary), transaction(everyday, "2026-11-05", "1200", salary),
                transaction(euros, "2026-11-09", "1", salary), transaction(everyday, "2026-11-06", "-7", health));

        CategoryPaymentsDto payments = november(salary);

        assertEquals(List.of("2026-09 1000.00 true 0", "2026-10 0.00 true 0", "2026-11 1200.00 false 1"), payments.months().stream()
                .map(month -> month.month() + " " + month.amount() + " " + month.complete() + " " + month.leftOut()).toList());
        assertEquals(1, payments.withoutRate());
        assertNull(payments.payments().get(0).converted());
    }

    @Test
    void testSaysWhichMonthsOfThePeriodAreNotComplete() {
        when(imports.findByUser(user)).thenReturn(List.of(statement(everyday, "2026-09-01", "2026-10-20"), statement(euros, "2026-09-01", "2026-12-14")));
        found();

        assertEquals(List.of(new IncompleteAccountDto("Account 1", months("2026-10", "2026-11"))),
                service.payments(user, 11, FIRST.minusMonths(1), LAST, null, 0).incomplete());
        assertEquals(List.of(), service.payments(user, 11, FIRST, LAST, 2L, 0).incomplete());
    }

    @Test
    void testAnOldRateIsReportedOnlyIfAPaymentOfTheCategoryNeedsIt() {
        LocalDate stored = LocalDate.of(2026, 11, 2);
        when(exchangeRates.between(any(), any(), any())).thenReturn((from, to, day) -> Optional.of(new DayRate(BigDecimal.TEN, stored)));
        found(transaction(euros, "2026-11-20", "-1", groceries), transaction(euros, "2026-11-03", "-1", health));

        assertEquals(stored, november(groceries).oldRateDay());
        assertNull(november(health).oldRateDay());
    }

    @Test
    void testTheFigureIsOfAllPaymentsAndNotOnlyOfThePage() {
        found(IntStream.rangeClosed(1, 201).mapToObj(i -> transaction(everyday, "2026-11-05", "-" + i, groceries))
                .toArray(BankTransaction[]::new));

        CategoryPaymentsDto first = november(groceries);
        CategoryPaymentsDto last = service.payments(user, 11, FIRST, LAST, null, 2);

        assertEquals(100, first.payments().size());
        assertEquals(201, first.payments().get(0).transaction().id());
        assertTrue(first.more());
        assertEquals(1, last.payments().size());
        assertEquals(1, last.payments().get(0).transaction().id());
        assertFalse(last.more());
        assertEquals(new BigDecimal("20301.00"), first.category().amount());
        assertEquals(first.category(), last.category());
        assertFalse(service.payments(user, 11, FIRST, LAST, null, 3).more());
    }

    @Test
    void testACategoryWithoutAFigureIsNotFound() {
        Category investing = category(13, StandardCategory.INVESTING);
        when(categories.findAvailable(13L, user)).thenReturn(Optional.of(investing));

        assertThrows(NotFoundException.class, () -> service.payments(user, 13, FIRST, LAST, null, 0));
        assertThrows(NotFoundException.class, () -> service.payments(user, 99, FIRST, LAST, null, 0));
    }

    @Test
    void testThePaymentsOfAJointAccountCanBeInvestmentsButNoContributions() {
        BankAccount ours = new BankAccount(user, Bank.REVOLUT, "HUF", "Ours", true);
        ReflectionTestUtils.setField(ours, "id", 3L);
        Category investing = category(13, StandardCategory.INVESTING);
        when(categories.findAvailable(13L, user)).thenReturn(Optional.of(investing));
        when(accounts.findByUserOrderById(user)).thenReturn(List.of(everyday, ours));
        BankTransaction marked = transaction(ours, "2026-11-03", "70", investing);
        marked.setKind(TransactionKind.TRANSFER);
        marked.setPaidByUser(true);
        found(transaction(ours, "2026-11-02", "-50", investing), marked);

        CategoryPaymentsDto payments = service.jointPayments(user, 13, FIRST, LAST, 3L, 0);

        assertEquals(new BigDecimal("50.00"), payments.category().amount());
        assertEquals(1, payments.payments().size());
        assertEquals("Ours", payments.accountName());
        assertThrows(NotFoundException.class, () -> service.jointPayments(user, 13, FIRST, LAST, 1L, 0));
        when(categories.findAvailable(14L, user)).thenReturn(Optional.of(category(14, StandardCategory.OWN_TRANSFER)));
        assertThrows(NotFoundException.class, () -> service.jointPayments(user, 14, FIRST, LAST, null, 0));
    }

    private Category subcategory(long id, String name, Category parent) {
        Category subcategory = new Category(user, name, parent.getType(), false);
        subcategory.setId(id);
        subcategory.setParent(parent);
        return subcategory;
    }

    @Test
    void testThePaymentsOfACategoryIncludeThoseOfItsSubcategoriesAndCanBeNarrowed() {
        Category fuel = subcategory(21, "Fuel", health);
        Category service = subcategory(22, "Service", health);
        when(categories.findAvailable(21L, user)).thenReturn(Optional.of(fuel));
        found(transaction(everyday, "2026-09-05", "-100", health), transaction(everyday, "2026-10-05", "-60", fuel),
                transaction(everyday, "2026-11-04", "-30", health), transaction(everyday, "2026-11-05", "-500", fuel),
                transaction(everyday, "2026-11-06", "40", service), transaction(euros, "2026-11-09", "-1", service),
                transaction(everyday, "2026-11-07", "-7", groceries));
        CategoryAmountDto whole = new CategoryAmountDto(12L, null, StandardCategory.HEALTH, false, new BigDecimal("490.00"), new BigDecimal("30.00"),
                List.of(new SubcategoryAmountDto(21L, "Fuel", false, new BigDecimal("500.00")), new SubcategoryAmountDto(22L, "Service", false, new BigDecimal("-40.00"))));

        CategoryPaymentsDto all = november(health);

        assertEquals(whole, all.category());
        assertNull(all.subcategory());
        assertEquals(new BigDecimal("80.00"), all.usual().amount());
        assertEquals(List.of("100.00", "60.00", "490.00"), all.months().stream().map(month -> month.amount().toString()).toList());
        assertEquals(List.of(6L, 5L, 4L, 3L), all.payments().stream().map(one -> one.transaction().id()).toList());
        assertEquals(1, all.withoutRate());

        CategoryPaymentsDto narrowed = november(fuel);

        assertEquals(whole, narrowed.category());
        assertEquals(new SubcategoryAmountDto(21L, "Fuel", false, new BigDecimal("500.00")), narrowed.subcategory());
        assertEquals(new BigDecimal("30.00"), narrowed.usual().amount());
        assertEquals(List.of("0.00", "60.00", "500.00"), narrowed.months().stream().map(month -> month.amount().toString()).toList());
        assertEquals(List.of(4L), narrowed.payments().stream().map(one -> one.transaction().id()).toList());
        assertEquals(0, narrowed.withoutRate());
    }

    @Test
    void testASubcategoryWithoutPaymentsHasAFigureOfZero() {
        Category fuel = subcategory(21, "Fuel", health);
        when(categories.findAvailable(21L, user)).thenReturn(Optional.of(fuel));
        found();

        CategoryPaymentsDto payments = november(fuel);

        assertEquals(new CategoryAmountDto(12L, null, StandardCategory.HEALTH, false, new BigDecimal("0.00"), new BigDecimal("0.00"), List.of()),
                payments.category());
        assertEquals(new SubcategoryAmountDto(21L, "Fuel", false, new BigDecimal("0.00")), payments.subcategory());
    }
}
