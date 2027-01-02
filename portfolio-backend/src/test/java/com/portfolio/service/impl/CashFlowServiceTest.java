package com.portfolio.service.impl;

import com.portfolio.dto.CashFlowDto;
import com.portfolio.dto.CashFlowDto.CategoryAmountDto;
import com.portfolio.dto.CashFlowDto.IncompleteDto;
import com.portfolio.dto.statement.TransferPairDto;
import com.portfolio.dto.statement.TransferPairDto.PairType;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.ConfirmedBalance;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.Bank;
import com.portfolio.entity.enums.CategoryType;
import com.portfolio.entity.enums.MainCurrency;
import com.portfolio.entity.enums.StandardCategory;
import com.portfolio.exception.NotFoundException;
import com.portfolio.mapper.BankMapper;
import com.portfolio.mapper.CategoryMapper;
import com.portfolio.repository.BankAccountRepository;
import com.portfolio.repository.BankTransactionRepository;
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
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CashFlowServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);
    private static final LocalDate FIRST = LocalDate.of(2026, 11, 1);
    private static final LocalDate LAST = LocalDate.of(2026, 11, 30);

    @Mock
    private BankAccountRepository accounts;
    @Mock
    private BankTransactionRepository transactions;
    @Mock
    private StatementImportRepository imports;
    @Mock
    private ConfirmedBalanceRepository confirmedBalances;
    @Mock
    private OwnTransferService ownTransfers;
    @Mock
    private ExchangeRateService exchangeRates;
    @Mock
    private NetWorthService netWorth;

    private final User user = User.builder().id(1).build();
    private final BankAccount everyday = account(1, "HUF", false);
    private final BankAccount euros = account(2, "EUR", false);
    private final Category salary = category(10, StandardCategory.SALARY);
    private final Category groceries = category(11, StandardCategory.GROCERIES);
    private final Category health = category(12, StandardCategory.HEALTH);
    private final Category ownTransfer = category(13, StandardCategory.OWN_TRANSFER);
    private final Category jointAccount = category(14, StandardCategory.JOINT_ACCOUNT);
    private CashFlowService service;
    private long lastId;

    private BankAccount account(long id, String currency, boolean joint) {
        BankAccount account = new BankAccount(user, Bank.REVOLUT, currency, "Account " + id, joint);
        ReflectionTestUtils.setField(account, "id", id);
        return account;
    }

    private static Category category(long id, StandardCategory standard) {
        Category category = new Category(standard);
        category.setId(id);
        return category;
    }

    private BankTransaction transaction(BankAccount account, String day, String amount, String fee, Category category) {
        BankTransaction transaction = new BankTransaction(statement(account, day, day), "fingerprint");
        transaction.setId(++lastId);
        transaction.setStartedAt(LocalDate.parse(day).atTime(12, 0));
        transaction.setCompletedAt(LocalDate.parse(day).atTime(12, 0));
        transaction.setAmount(new BigDecimal(amount));
        transaction.setFee(new BigDecimal(fee));
        transaction.setCategory(category);
        return transaction;
    }

    private StatementImport statement(BankAccount account, String first, String last) {
        StatementImport statement = new StatementImport(account, Instant.EPOCH, LocalDate.parse(first), LocalDate.parse(last), 1);
        ReflectionTestUtils.setField(statement, "id", ++lastId);
        return statement;
    }

    @BeforeEach
    void setUp() {
        user.setMainCurrency(MainCurrency.HUF);
        service = new CashFlowService(new CashFlowSource(accounts, transactions, imports, confirmedBalances, ownTransfers, exchangeRates,
                Clock.fixed(TODAY.atTime(12, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC)),
                netWorth, Mappers.getMapper(CategoryMapper.class), Mappers.getMapper(BankMapper.class));
        lenient().when(accounts.findByUserOrderById(user)).thenReturn(List.of(everyday, euros));
        lenient().when(exchangeRates.between(any(), any(), any())).thenReturn((from, to, day) ->
                Optional.of(new DayRate(from.equals(to) ? BigDecimal.ONE : new BigDecimal("400.123"), day)));
        lenient().when(ownTransfers.categoryOf(PairType.OWN_TRANSFER)).thenReturn(ownTransfer);
        lenient().when(ownTransfers.categoryOf(PairType.JOINT_ACCOUNT)).thenReturn(jointAccount);
    }

    private CashFlowDto november(BankTransaction... found) {
        lenient().when(transactions.findCompletedBetween(any(), any(), any())).thenReturn(Arrays.asList(found));
        return service.cashFlow(user, FIRST, LAST, null);
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(new BigDecimal(expected), actual);
    }

    @Test
    void testRoundsOnlyTheSums() {
        // 0.401 forints each, which would be 1.20 if each was rounded
        BigDecimal cent = new BigDecimal("0.401");
        when(exchangeRates.between(Set.of("HUF", "EUR"), FIRST, LAST)).thenReturn((from, to, day) ->
                Optional.of(new DayRate(cent, day)));

        CashFlowDto flow = november(transaction(euros, "2026-11-02", "-1", "0", groceries),
                transaction(euros, "2026-11-03", "-1", "0", groceries), transaction(euros, "2026-11-04", "-1.99", "0", groceries));

        assertAmount("1.60", flow.moneyOut());
        assertAmount("1.60", flow.spending().get(0).amount());
    }

    @Test
    void testARefundReducesItsCategoryAndCanMakeItNegative() {
        CashFlowDto flow = november(transaction(everyday, "2026-11-02", "1000", "0", salary),
                transaction(everyday, "2026-11-03", "-300", "0", groceries), transaction(everyday, "2026-11-04", "500", "0", health));

        assertAmount("-200.00", flow.moneyOut());
        assertAmount("1200.00", flow.saved());
        assertEquals(new BigDecimal("1.2000"), flow.savingsRate());
        assertEquals(List.of(StandardCategory.GROCERIES, StandardCategory.HEALTH), flow.spending().stream().map(CashFlowDto.CategoryAmountDto::standard).toList());
        assertAmount("-500.00", flow.spending().get(1).amount());
    }

    @Test
    void testThereIsNoRateWithoutIncome() {
        assertNull(november(transaction(everyday, "2026-11-03", "-300", "0", groceries)).savingsRate());
        assertNull(november(transaction(everyday, "2026-11-03", "-300", "0", salary)).savingsRate());
    }

    @Test
    void testAPairOverridesTheCategoryOfItsTransactions() {
        BankTransaction own = transaction(everyday, "2026-11-02", "-1000", "5", groceries);
        BankTransaction toJoint = transaction(everyday, "2026-11-03", "-2000", "0", ownTransfer);
        BankTransaction fromJoint = transaction(everyday, "2026-11-04", "500", "0", null);
        when(ownTransfers.pairsOf(user)).thenReturn(Map.of(own.getId(), pair(PairType.OWN_TRANSFER),
                toJoint.getId(), pair(PairType.JOINT_ACCOUNT), fromJoint.getId(), pair(PairType.JOINT_ACCOUNT)));

        CashFlowDto flow = november(own, toJoint, fromJoint);

        assertAmount("1505.00", flow.moneyOut());
        assertAmount("5.00", flow.fees());
        assertEquals(List.of(StandardCategory.JOINT_ACCOUNT), flow.spending().stream().map(CashFlowDto.CategoryAmountDto::standard).toList());
        assertEquals(0, flow.withoutCategory());
    }

    private static TransferPairDto pair(PairType type) {
        return new TransferPairDto(type, "Other", FIRST, 99L, null);
    }

    @Test
    void testTheFeeOfAMoveToAPocketIsMoneyOut() {
        BankTransaction move = transaction(everyday, "2026-11-02", "-1000", "3", null);
        BankTransaction unknown = transaction(everyday, "2026-11-02", "-70", "2", null);
        when(transactions.findMoves(List.of(move, unknown))).thenReturn(Set.of(move.getId()));

        CashFlowDto flow = november(move, unknown);

        assertAmount("3.00", flow.moneyOut());
        assertEquals(1, flow.withoutCategory());
    }

    @Test
    void testACategoryOfTheUserCountsByItsType() {
        Category pets = new Category(user, "Pets", CategoryType.SPENDING, false);
        pets.setId(20L);

        CashFlowDto flow = november(transaction(everyday, "2026-11-02", "-70", "0", pets));

        assertEquals("Pets", flow.spending().get(0).name());
        assertAmount("70.00", flow.moneyOut());
    }

    @Test
    void testUnknownAndOldRatesAreReported() {
        LocalDate stored = LocalDate.of(2026, 11, 6);
        when(exchangeRates.between(any(), any(), any())).thenReturn((from, to, day) ->
                day.isBefore(stored) ? Optional.empty() : Optional.of(new DayRate(BigDecimal.TEN, stored)));

        CashFlowDto flow = november(transaction(euros, "2026-11-02", "-1", "0", groceries),
                transaction(euros, "2026-11-11", "-1", "0", groceries));
        assertEquals(1, flow.withoutRate());
        assertAmount("10.00", flow.moneyOut());
        assertNull(flow.oldRateDay());

        assertEquals(stored, november(transaction(euros, "2026-11-12", "-1", "0", groceries)).oldRateDay());
        // an own transfer needs no rate
        assertEquals(0, november(transaction(euros, "2026-11-02", "-1", "0", ownTransfer)).withoutRate());
    }

    @Test
    void testAnAccountThatEndsEarlyMakesTheMonthsFromThereNotComplete() {
        when(imports.findByUser(user)).thenReturn(List.of(statement(everyday, "2026-01-05", "2026-10-20"),
                statement(euros, "2026-01-01", "2026-12-14")));

        CashFlowDto year = service.cashFlow(user, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), null);

        // the current month is not complete either
        assertEquals(List.of(new IncompleteDto(1L, months("2026-10", "2026-11", "2026-12")), new IncompleteDto(2L, months("2026-12"))),
                year.incomplete());
        assertEquals(LocalDate.of(2026, 1, 5), year.accounts().get(0).dataFrom());
        assertEquals(LocalDate.of(2026, 10, 20), year.accounts().get(0).dataUntil());
        assertEquals(List.of(new IncompleteDto(2L, months("2026-12"))),
                service.cashFlow(user, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 2L).incomplete());
        // only the chosen days have to be there
        assertEquals(List.of(), service.cashFlow(user, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 20), null).incomplete());
    }

    private static List<YearMonth> months(String... months) {
        return Arrays.stream(months).map(YearMonth::parse).toList();
    }

    @Test
    void testAMonthMissingBetweenTwoStatementsIsNotComplete() {
        when(imports.findByUser(user)).thenReturn(List.of(statement(everyday, "2026-05-02", "2026-06-28"),
                statement(everyday, "2026-08-03", "2026-12-31")));

        CashFlowDto year = service.cashFlow(user, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 1L);

        // nothing is known about the time before the first statement, and an account may not have existed then
        assertEquals(List.of(new IncompleteDto(1L, months("2026-07"))), year.incomplete());
    }

    /** The months of 2026 that are not complete with statements of those days. */
    private List<YearMonth> incompleteWith(String... firstAndLastDays) {
        when(imports.findByUser(user)).thenReturn(IntStream.range(0, firstAndLastDays.length / 2)
                .mapToObj(i -> statement(everyday, firstAndLastDays[2 * i], firstAndLastDays[2 * i + 1])).toList());
        return service.cashFlow(user, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 1L).incomplete().stream()
                .flatMap(account -> account.months().stream()).toList();
    }

    @Test
    void testALongHoleBetweenTwoStatementsMarksTheMonthsItReachesInto() {
        assertEquals(months("2026-10", "2026-11"), incompleteWith("2026-11-28", "2026-12-31", "2026-01-01", "2026-10-05"));
        // three days of October are too few to say something
        assertEquals(months("2026-11"), incompleteWith("2026-01-01", "2026-10-28", "2026-11-20", "2026-12-31"));
        assertEquals(months("2026-10", "2026-11"), incompleteWith("2026-01-01", "2026-10-27", "2026-11-20", "2026-12-31"));
    }

    @Test
    void testAShortHoleSaysNothing() {
        assertEquals(List.of(), incompleteWith("2026-01-01", "2026-09-24", "2026-10-04", "2026-12-31"));
        // 14 days, then 15
        assertEquals(List.of(), incompleteWith("2026-01-01", "2026-09-05", "2026-09-20", "2026-12-31"));
        assertEquals(months("2026-09"), incompleteWith("2026-01-01", "2026-09-05", "2026-09-21", "2026-12-31"));
    }

    @Test
    void testOverlappingStatementsHaveNoHole() {
        assertEquals(List.of(), incompleteWith("2026-01-01", "2026-12-31", "2026-02-01", "2026-03-01", "2026-06-01", "2026-07-01"));
    }

    @Test
    void testAHoleOutsideTheChosenDaysDoesNotMatter() {
        when(imports.findByUser(user)).thenReturn(List.of(statement(everyday, "2026-01-01", "2026-10-05"),
                statement(everyday, "2026-11-28", "2026-12-31")));

        assertEquals(List.of(), service.cashFlow(user, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 5), 1L).incomplete());
        assertEquals(1, service.cashFlow(user, LocalDate.of(2026, 10, 10), LocalDate.of(2026, 10, 11), 1L).incomplete().size());
    }

    @Test
    void testAnAccountWithoutAStatementHasNoDays() {
        CashFlowDto flow = november();

        assertNull(flow.accounts().get(0).dataUntil());
        assertEquals(List.of(), flow.incomplete());
        assertAmount("0.00", flow.saved());
    }

    @Test
    void testAnOtpStatementReachesToTheDayOfItsBalance() {
        StatementImport statement = statement(everyday, "2026-11-02", "2026-11-20");
        when(imports.findByUser(user)).thenReturn(List.of(statement));
        when(confirmedBalances.findByUser(user)).thenReturn(List.of(new ConfirmedBalance(statement, LAST, true, BigDecimal.ZERO)));

        CashFlowDto flow = november();

        assertEquals(LAST, flow.accounts().get(0).dataUntil());
        assertEquals(List.of(), flow.incomplete());
    }

    @Test
    void testWithoutDaysItIsTheMonthOfTheNewestData() {
        assertEquals(LocalDate.of(2026, 12, 1), service.cashFlow(user, null, null, null).from());

        when(imports.findByUser(user)).thenReturn(List.of(statement(everyday, "2026-08-01", "2026-09-10"),
                statement(euros, "2026-01-01", "2026-02-14")));
        CashFlowDto flow = service.cashFlow(user, null, null, null);
        assertEquals(LocalDate.of(2026, 9, 1), flow.from());
        assertEquals(LocalDate.of(2026, 9, 30), flow.to());
        assertEquals(LocalDate.of(2026, 2, 28), service.cashFlow(user, null, null, 2L).to());
    }

    @Test
    void testAJointAccountIsNeitherOfferedNorShown() {
        BankAccount ours = account(3, "HUF", true);
        when(accounts.findByUserOrderById(user)).thenReturn(List.of(everyday, ours));

        assertEquals(1, november().accounts().size());
        assertThrows(NotFoundException.class, () -> service.cashFlow(user, FIRST, LAST, 3L));
    }

    @Test
    void testRefusesDaysThatMakeNoSense() {
        assertThrows(ResponseStatusException.class, () -> service.cashFlow(user, LAST, FIRST, null));
        assertThrows(ResponseStatusException.class, () -> service.cashFlow(user, null, LAST, null));
        LocalDate tooLate = LocalDate.of(2028, 1, 1);
        assertThrows(ResponseStatusException.class, () -> service.cashFlow(user, FIRST, tooLate, null));
    }

    private CashFlowDto withData(String first, String last, BankTransaction... found) {
        when(imports.findByUser(user)).thenReturn(List.of(statement(everyday, first, last)));
        return november(found);
    }

    @Test
    void testIncomeIsGivenPerCategoryAndSpendingSaysWhetherItIsFixed() {
        Category housing = category(15, StandardCategory.HOUSING);
        Category other = category(16, StandardCategory.OTHER_INCOME);

        CashFlowDto flow = november(transaction(everyday, "2026-11-02", "100", "0", other), transaction(everyday, "2026-11-03", "900", "0", salary),
                transaction(everyday, "2026-11-04", "-300", "0", housing), transaction(everyday, "2026-11-05", "-200", "0", groceries));

        assertEquals(List.of(StandardCategory.SALARY, StandardCategory.OTHER_INCOME), flow.income().stream().map(CashFlowDto.CategoryAmountDto::standard).toList());
        assertAmount("900.00", flow.income().get(0).amount());
        assertEquals(List.of(true, false), flow.spending().stream().map(CashFlowDto.CategoryAmountDto::fixed).toList());
    }

    @Test
    void testShowsTheLastSixMonthsOfThePeriod() {
        CashFlowDto flow = withData("2026-01-05", "2026-11-20",
                transaction(everyday, "2026-05-31", "-1", "0", groceries), transaction(everyday, "2026-06-01", "-20", "1", groceries),
                transaction(everyday, "2026-06-30", "500", "0", salary), transaction(everyday, "2026-06-30", "-9", "0", null),
                transaction(everyday, "2026-11-30", "-40", "0", groceries));

        assertEquals(months("2026-06", "2026-07", "2026-08", "2026-09", "2026-10", "2026-11"), flow.months().stream().map(CashFlowDto.MonthDto::month).toList());
        assertAmount("500.00", flow.months().get(0).moneyIn());
        assertAmount("21.00", flow.months().get(0).moneyOut());
        assertEquals(1, flow.months().get(0).leftOut());
        assertEquals(List.of(true, true, true, true, true, false), flow.months().stream().map(CashFlowDto.MonthDto::complete).toList());
        // they are only in the months
        assertEquals(1, flow.transactions());
        assertAmount("40.00", flow.moneyOut());
        assertEquals(0, flow.withoutCategory());
    }

    @Test
    void testMonthsWithoutAnyDataAreLeftOut() {
        when(imports.findByUser(user)).thenReturn(List.of(statement(everyday, "2026-09-05", "2026-10-20")));

        CashFlowDto year = service.cashFlow(user, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), null);

        assertEquals(months("2026-09", "2026-10"), year.months().stream().map(CashFlowDto.MonthDto::month).toList());
        assertNull(year.changes());
        assertEquals(List.of(), service.cashFlow(user, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), null).months());
        assertEquals(List.of(), service.cashFlow(user, FIRST, LAST, 2L).months());
    }

    @Test
    void testChangesAreSortedByTheirDifferenceFromTheAverageOfThreeMonths() {
        Category transport = category(17, StandardCategory.TRANSPORT);
        Category housing = category(18, StandardCategory.HOUSING);

        CashFlowDto flow = withData("2026-01-05", "2026-11-30",
                transaction(everyday, "2026-07-31", "-9000", "0", groceries),
                transaction(everyday, "2026-08-01", "-100", "0", groceries), transaction(everyday, "2026-10-31", "-200", "0", groceries),
                transaction(everyday, "2026-09-10", "-1000", "0", health), transaction(everyday, "2026-09-11", "-1", "0", null),
                transaction(everyday, "2026-08-03", "-50", "0", housing), transaction(everyday, "2026-09-03", "-50", "0", housing),
                transaction(everyday, "2026-10-03", "-50", "0", housing), transaction(everyday, "2026-11-03", "-50", "0", housing),
                transaction(everyday, "2026-11-04", "-70", "0", transport), transaction(everyday, "2026-11-05", "-300", "0", groceries),
                transaction(everyday, "2026-11-06", "-1", "0", null));

        assertEquals(months("2026-08", "2026-09", "2026-10"), flow.changes().months());
        assertEquals(2, flow.changes().leftOut());
        // what stayed the same is not a change
        assertEquals(List.of("HEALTH 0.00 333.33", "GROCERIES 300.00 100.00", "TRANSPORT 70.00 0.00"), flow.changes().categories().stream()
                .map(change -> change.standard() + " " + change.amount() + " " + change.usual()).toList());
    }

    @Test
    void testComparesWithFewerMonthsIfTheDataStartsLater() {
        CashFlowDto flow = withData("2026-10-01", "2026-11-30",
                transaction(everyday, "2026-10-05", "-100", "0", groceries), transaction(everyday, "2026-11-05", "-300", "0", groceries));

        assertEquals(months("2026-10"), flow.changes().months());
        assertAmount("100.00", flow.changes().categories().get(0).usual());

        CashFlowDto first = withData("2026-11-01", "2026-11-30", transaction(everyday, "2026-11-05", "-300", "0", groceries));
        assertEquals(new CashFlowDto.ChangesDto(List.of(), 0, List.of()), first.changes());
    }

    @Test
    void testAMonthWithoutAllStatementsIsNotComparedWith() {
        BankTransaction[] rents = {transaction(everyday, "2026-08-02", "-90", "0", groceries), transaction(everyday, "2026-10-02", "-90", "0", groceries),
                transaction(everyday, "2026-11-02", "-90", "0", groceries)};
        StatementImport later = statement(everyday, "2026-10-01", "2026-11-30");
        when(imports.findByUser(user)).thenReturn(List.of(statement(everyday, "2026-08-01", "2026-08-31"), later));

        CashFlowDto flow = november(rents);
        assertEquals(months("2026-08", "2026-10"), flow.changes().months());
        assertEquals(List.of(), flow.changes().categories());

        // another account that is in use in November, but has data from the middle of October only
        when(imports.findByUser(user)).thenReturn(List.of(statement(everyday, "2026-08-01", "2026-08-31"), later, statement(euros, "2026-10-15", "2026-11-30")));
        assertEquals(List.of(), november(rents).changes().months());

        // one that is no longer in use
        when(imports.findByUser(user)).thenReturn(List.of(later, statement(euros, "2026-01-01", "2026-05-31")));
        assertEquals(months("2026-10"), november(rents).changes().months());
    }

    @Test
    void testAMonthThatTheDataStartsInTheMiddleOfIsNotComplete() {
        CashFlowDto flow = withData("2026-09-20", "2026-11-30");

        assertEquals(List.of(false, true, true), flow.months().stream().map(CashFlowDto.MonthDto::complete).toList());
        assertEquals(months("2026-10"), flow.changes().months());
        assertEquals(List.of(true, true, true), withData("2026-09-04", "2026-11-30").months().stream().map(CashFlowDto.MonthDto::complete).toList());

        when(imports.findByUser(user)).thenReturn(List.of(statement(everyday, "2026-09-01", "2026-11-30"), statement(euros, "2026-11-01", "2026-11-30")));
        assertEquals(List.of(true, true, true), november().months().stream().map(CashFlowDto.MonthDto::complete).toList());
    }

    @Test
    void testOnlyAWholeMonthIsCompared() {
        assertNull(service.cashFlow(user, FIRST, LAST.minusDays(1), null).changes());
        assertNull(service.cashFlow(user, FIRST.minusMonths(1), LAST, null).changes());
    }

    private Category subcategory(long id, String name, Category parent) {
        Category subcategory = new Category(user, name, parent.getType(), false);
        subcategory.setId(id);
        subcategory.setParent(parent);
        return subcategory;
    }

    private static String line(CategoryAmountDto category) {
        return "%d %s = %s + %s".formatted(category.id(), category.amount(), category.own(),
                category.subcategories().stream().map(one -> one.name() + " " + one.amount()).toList());
    }

    @Test
    void testACategoryCountsItsSubcategoriesOnce() {
        Category fuel = subcategory(21, "Fuel", health);
        Category repairs = subcategory(22, "Service", health);

        CashFlowDto flow = november(transaction(everyday, "2026-11-02", "-500", "4", fuel), transaction(everyday, "2026-11-03", "-400", "0", groceries),
                transaction(everyday, "2026-11-04", "-300", "0", health), transaction(everyday, "2026-11-05", "-200", "0", fuel),
                // given back for something bought earlier
                transaction(everyday, "2026-11-06", "150", "0", repairs));

        assertEquals(List.of("12 850.00 = 300.00 + [Fuel 700.00, Service -150.00]", "11 400.00 = 400.00 + []"),
                flow.spending().stream().map(CashFlowServiceTest::line).toList());
        assertAmount("1254.00", flow.moneyOut());
        assertAmount("4.00", flow.fees());
        assertEquals(List.of(), flow.income());
    }

    @Test
    void testAWholeCategoryIsListedIfOnlyItsSubcategoriesAreUsed() {
        Category bonus = subcategory(21, "Bonus", salary);
        Category fuel = subcategory(22, "Fuel", health);

        CashFlowDto flow = november(transaction(everyday, "2026-11-02", "1000", "0", bonus), transaction(everyday, "2026-11-03", "-70", "0", fuel));

        assertEquals(List.of("10 1000.00 = 0.00 + [Bonus 1000.00]"), flow.income().stream().map(CashFlowServiceTest::line).toList());
        assertEquals(List.of("12 70.00 = 0.00 + [Fuel 70.00]"), flow.spending().stream().map(CashFlowServiceTest::line).toList());
        assertAmount("1000.00", flow.moneyIn());
        assertAmount("930.00", flow.saved());
    }

    @Test
    void testASubcategoryOfInvestingIsInvested() {
        Category shares = subcategory(21, "Shares", category(15, StandardCategory.INVESTING));

        CashFlowDto flow = november(transaction(everyday, "2026-11-02", "-1000", "0", shares));

        assertAmount("1000.00", flow.invested());
        assertAmount("0.00", flow.moneyOut());
        assertEquals(List.of(), flow.spending());
    }

    @Test
    void testWhatChangedIsOfWholeCategories() {
        when(imports.findByUser(user)).thenReturn(List.of(statement(everyday, "2026-10-01", "2026-12-14")));
        Category fuel = subcategory(21, "Fuel", health);
        Category repairs = subcategory(22, "Service", health);

        // health 100 and 110, of which only a part moved from one subcategory to another. Groceries 50 and 20
        CashFlowDto flow = november(transaction(everyday, "2026-10-02", "-100", "0", fuel), transaction(everyday, "2026-10-03", "-50", "0", groceries),
                transaction(everyday, "2026-11-02", "-90", "0", repairs), transaction(everyday, "2026-11-02", "-20", "0", health),
                transaction(everyday, "2026-11-03", "-20", "0", groceries));

        assertEquals(List.of("11 20.00 50.00", "12 110.00 100.00"), flow.changes().categories().stream()
                .map(change -> change.id() + " " + change.amount() + " " + change.usual()).toList());
    }
}
