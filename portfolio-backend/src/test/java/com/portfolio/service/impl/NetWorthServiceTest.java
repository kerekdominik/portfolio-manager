package com.portfolio.service.impl;

import com.portfolio.dto.NetWorthDto;
import com.portfolio.dto.NetWorthDto.MonthWorthDto;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.HoldingSnapshot;
import com.portfolio.entity.ManualSale;
import com.portfolio.entity.Portfolio;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.Bank;
import com.portfolio.entity.enums.InvestmentAccount;
import com.portfolio.entity.enums.MainCurrency;
import com.portfolio.entity.enums.StandardCategory;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.HoldingSnapshotRepository;
import com.portfolio.repository.ManualSaleRepository;
import com.portfolio.repository.PortfolioAssetRepository;
import com.portfolio.service.impl.CashFlowEntries.OtherSide;
import com.portfolio.service.impl.CashFlowEntries.Period;
import com.portfolio.service.impl.DataCoverage.Span;
import com.portfolio.service.impl.ExchangeRateService.DayRate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/** All prices are in dollars at one forint each, unless a test says otherwise. */
@ExtendWith(MockitoExtension.class)
class NetWorthServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 4, 10);
    private static final Period YEAR_BEFORE = new Period(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
    private static final Period FEBRUARY = Period.of(YearMonth.of(2027, 2));
    private static final Period MARCH = Period.of(YearMonth.of(2027, 3));

    @Mock
    private BankTransactionRepository transactions;
    @Mock
    private ConfirmedBalanceService confirmedBalances;
    @Mock
    private HoldingSnapshotRepository savedDays;
    @Mock
    private ManualSaleRepository sales;
    @Mock
    private PortfolioAssetRepository holdings;
    @Mock
    private ExchangeRateService exchangeRates;

    private final User user = User.builder().id(1).build();
    private final BankAccount everyday = account(1, "HUF");
    private final Category investing = category(StandardCategory.INVESTING);
    private final Category groceries = category(StandardCategory.GROCERIES);
    private final Category ownTransfer = category(StandardCategory.OWN_TRANSFER);
    private final Category salary = category(StandardCategory.SALARY);
    private final Map<BankAccount, List<BankTransaction>> rows = new HashMap<>();
    private final Map<Long, OtherSide> otherSides = new HashMap<>();
    private final List<HoldingSnapshot> saved = new ArrayList<>();
    private final List<PortfolioAsset> held = new ArrayList<>();
    private final List<ManualSale> sold = new ArrayList<>();
    private NetWorthService service;
    private long lastId;

    private BankAccount account(long id, String currency) {
        BankAccount account = new BankAccount(user, Bank.REVOLUT, currency, "Account " + id, false);
        ReflectionTestUtils.setField(account, "id", id);
        return account;
    }

    private static Category category(StandardCategory standard) {
        Category category = new Category(standard);
        category.setId(10L + standard.ordinal());
        return category;
    }

    @BeforeEach
    void setUp() {
        user.setMainCurrency(MainCurrency.HUF);
        service = new NetWorthService(new AccountHistories(transactions, confirmedBalances),
                new PortfolioHistories(savedDays, sales, holdings), new InvestmentMoneyHistories(transactions), exchangeRates);
        lenient().when(transactions.findInvested(any())).thenAnswer(call -> rows.values().stream().flatMap(List::stream)
                .filter(row -> row.getCategory() == investing).toList());
        lenient().when(transactions.findByAccount(any())).thenAnswer(call -> rows.getOrDefault(call.<BankAccount>getArgument(0), List.of()));
        lenient().when(exchangeRates.between(any(), any(), any())).thenReturn((from, to, day) -> Optional.of(new DayRate(BigDecimal.ONE, day)));
        lenient().when(savedDays.findFirstDay()).thenAnswer(call -> saved.stream().map(HoldingSnapshot::getDay).min(Comparator.naturalOrder()));
        lenient().when(savedDays.findFirstWithPrice(user)).thenAnswer(call -> saved.stream().filter(one -> one.getPrice() != null)
                .filter(one -> saved.stream().noneMatch(other -> other.getHoldingId().equals(one.getHoldingId())
                        && other.getPrice() != null && other.getDay().isBefore(one.getDay()))).toList());
        lenient().when(savedDays.findLastUntil(any(), any())).thenAnswer(call -> {
            LocalDate day = call.getArgument(1);
            List<HoldingSnapshot> until = saved.stream().filter(one -> !one.getDay().isAfter(day)).toList();
            return until.stream().filter(one -> until.stream().noneMatch(other -> other.getHoldingId().equals(one.getHoldingId())
                    && other.getDay().isAfter(one.getDay()))).toList();
        });
        lenient().when(sales.findByUserOrderById(user)).thenReturn(sold);
        lenient().when(holdings.findByPortfolioUser(user)).thenReturn(held);
    }

    /** Follows the row before it. The first one says what was on the account. */
    private BankTransaction row(BankAccount account, String day, int amount, int balanceAfter, Category category) {
        LocalDate date = LocalDate.parse(day);
        BankTransaction row = new BankTransaction(new StatementImport(account, Instant.EPOCH, date, date, 1), "fingerprint");
        row.setId(++lastId);
        row.setStartedAt(date.atTime(12, 0));
        row.setCompletedAt(date.atTime(12, 0));
        row.setAmount(BigDecimal.valueOf(amount));
        row.setFee(BigDecimal.ZERO);
        row.setBalanceAfter(BigDecimal.valueOf(balanceAfter));
        row.setCategory(category);
        row.setInvestedIn(category == investing ? InvestmentAccount.MANUAL : null);
        rows.computeIfAbsent(account, key -> new ArrayList<>()).add(row);
        return row;
    }

    private void saved(long holding, String day, int quantity, Integer price) {
        HoldingSnapshot snapshot = new HoldingSnapshot(holding, LocalDate.parse(day));
        snapshot.setQuantity(BigDecimal.valueOf(quantity));
        if (price != null) {
            snapshot.setPrice(BigDecimal.valueOf(price));
            snapshot.setPriceCurrency("USD");
        }
        saved.add(snapshot);
    }

    private PortfolioAsset holding(long id, String purchased, double price) {
        Portfolio portfolio = new Portfolio();
        portfolio.setUser(user);
        PortfolioAsset holding = new PortfolioAsset();
        holding.setId(id);
        holding.setPortfolio(portfolio);
        holding.setPurchaseDate(purchased == null ? null : LocalDate.parse(purchased));
        holding.setPriceWhenBought(price);
        return holding;
    }

    private void held(long id, String purchased, double price) {
        held.add(holding(id, purchased, price));
    }

    private PortfolioAsset held(long id, String purchased, double price, double quantity) {
        PortfolioAsset holding = holding(id, purchased, price);
        holding.setQuantity(quantity);
        held.add(holding);
        return holding;
    }

    private void sold(PortfolioAsset holding, String day, int quantity) {
        sold(holding, day, quantity, 10);
    }

    private void sold(PortfolioAsset holding, String day, int quantity, int price) {
        sold.add(new ManualSale(holding, LocalDate.parse(day), BigDecimal.valueOf(quantity), BigDecimal.valueOf(price), "USD"));
    }

    private NetWorthDto netWorth(Period period, YearMonth... fullMonths) {
        List<BankAccount> accounts = rows.keySet().stream().sorted(Comparator.comparing(BankAccount::getId)).toList();
        Map<Long, DataCoverage> coverage = new HashMap<>();
        Map<Long, Category> categories = new HashMap<>();
        rows.forEach((account, all) -> {
            coverage.put(account.getId(), new DataCoverage(List.of(new Span(all.get(0).getCompletedAt().toLocalDate(),
                    all.get(all.size() - 1).getCompletedAt().toLocalDate()))));
            all.stream().filter(row -> row.getCategory() != null).forEach(row -> categories.put(row.getId(), row.getCategory()));
        });
        CashFlowEntries entries = new CashFlowEntries(rows.values().stream().flatMap(List::stream).toList(), categories, Map.of(), otherSides,
                (from, to, day) -> Optional.of(new DayRate(BigDecimal.ONE, day)), "HUF");
        return service.netWorth(user, new CashFlowData(TODAY, period, accounts, List.of(), false, accounts, coverage, List.of(), List.of(),
                List.of(fullMonths), entries));
    }

    private static void assertAmount(int expected, BigDecimal actual) {
        assertEquals(BigDecimal.valueOf(expected).setScale(2), actual);
    }

    /** The first example of the spec. */
    @Test
    void testBeforeTheFirstSavedDayItIsTheChangeInCashAndWhatWasInvested() {
        row(everyday, "2025-12-20", 0, 1_000_000, salary);
        row(everyday, "2026-05-10", 720_000, 1_720_000, salary);
        row(everyday, "2026-06-10", -300_000, 1_420_000, investing);
        saved(1, "2027-01-10", 1, 3_000_000);

        NetWorthDto worth = netWorth(YEAR_BEFORE);

        assertAmount(720_000, worth.gain());
        assertTrue(worth.marketGainsMissing());
        assertEquals(LocalDate.of(2027, 1, 10), worth.portfolioSince());
        assertAmount(1_420_000, worth.cash());
        assertNull(worth.portfolio());
        assertNull(worth.total());
    }

    /** The second example of the spec. */
    @Test
    void testFromTheFirstSavedDayOnMarketGainsArePartOfIt() {
        row(everyday, "2027-01-20", 0, 1_450_000, salary);
        row(everyday, "2027-02-05", 130_000, 1_580_000, salary);
        row(everyday, "2027-02-10", -80_000, 1_500_000, investing);
        held(1, "2026-01-01", 1);
        saved(1, "2027-01-10", 1, 3_100_000);
        saved(1, "2027-01-31", 1, 3_180_000);
        saved(1, "2027-02-28", 1, 3_218_000);
        held(2, "2027-02-10", 80_000, 1);
        saved(2, "2027-02-10", 1, 80_000);
        saved(2, "2027-02-28", 1, 82_000);

        NetWorthDto worth = netWorth(FEBRUARY);

        assertAmount(170_000, worth.gain());
        assertFalse(worth.marketGainsMissing());
        assertAmount(4_800_000, worth.total());
        assertAmount(3_300_000, worth.portfolio());
        assertAmount(0, worth.newlyTracked());
        assertAmount(0, worth.movedOut());
        assertEquals(FEBRUARY.to(), worth.day());
    }

    @Test
    void testAHoldingOwnedBeforeTrackingBeganIsNewlyTrackedAndNoGain() {
        row(everyday, "2026-12-01", 0, 1_000, salary);
        saved(1, "2027-01-10", 1, 500);
        held(1, "2026-12-01", 400);
        held(2, "2024-03-01", 50);
        held(3, null, 0);
        saved(2, "2027-02-10", 10, 200);
        saved(2, "2027-02-28", 10, 230);
        saved(3, "2027-02-11", 1, 70);

        NetWorthDto worth = netWorth(FEBRUARY);

        assertAmount(2_070, worth.newlyTracked());
        assertAmount(300, worth.gain());
        assertAmount(2_870, worth.portfolio());
    }

    @Test
    void testAPurchaseEnteredLaterCountsFromItsDayAtWhatItCost() {
        row(everyday, "2026-12-01", 0, 10_000, salary);
        row(everyday, "2027-02-20", -1_000, 9_000, investing);
        saved(1, "2027-01-10", 1, 500);
        held(1, "2026-12-01", 400);
        held(2, "2027-02-20", 100, 10);
        saved(2, "2027-03-05", 10, 103);

        NetWorthDto february = netWorth(FEBRUARY);
        assertAmount(0, february.gain());
        assertAmount(1_500, february.portfolio());

        NetWorthDto march = netWorth(Period.of(YearMonth.of(2027, 3)));
        assertAmount(30, march.gain());
        assertAmount(0, march.newlyTracked());
    }

    /** Without bank data of that day nobody can tell what it was paid from, so what it cost is newly tracked on that day. */
    @Test
    void testAPurchaseBeforeTheBankDataCountsFromItsDayToo() {
        row(everyday, "2027-02-01", 0, 10_000, salary);
        saved(1, "2027-01-10", 1, 500);
        held(1, "2026-12-01", 400);
        held(2, "2027-01-20", 100, 10);
        saved(2, "2027-03-05", 10, 103);

        NetWorthDto march = netWorth(MARCH);

        assertAmount(0, march.newlyTracked());
        assertAmount(0, march.notInBank());
        assertAmount(30, march.gain());
    }

    @Test
    void testASoldHoldingIsNoLongerCountedAlsoWithoutASavedDayAfterwards() {
        row(everyday, "2026-12-01", 0, 1_000, salary);
        saved(1, "2027-01-10", 5, 100);
        saved(1, "2027-02-10", 5, 100);
        sold(holding(1, "2026-12-01", 80), "2027-02-11", 5);

        NetWorthDto worth = netWorth(FEBRUARY);

        assertAmount(0, worth.portfolio());
        // what it was sold for is still in Manual
        assertAmount(50, worth.brokerCash());
        assertAmount(-450, worth.gain());
    }

    @Test
    void testWhatWasOnANewlyAddedAccountIsNewlyTracked() {
        row(everyday, "2026-12-01", 0, 1_000, salary);
        BankAccount travel = account(2, "HUF");
        row(travel, "2027-02-10", -200, 4_800, groceries);
        saved(1, "2027-01-10", 1, 500);

        NetWorthDto worth = netWorth(FEBRUARY);

        assertAmount(5_000, worth.newlyTracked());
        assertAmount(-200, worth.gain());
        assertAmount(5_800, worth.cash());
    }

    @Test
    void testMoneyMovedToAnAccountNotInTheAppIsNoLossAndMoneyFromThereNoGain() {
        row(everyday, "2026-12-01", 0, 1_000, salary);
        otherSides.put(row(everyday, "2027-02-10", -300, 700, ownTransfer).getId(), new OtherSide(null, true));
        otherSides.put(row(everyday, "2027-02-11", 50, 750, ownTransfer).getId(), new OtherSide(null, true));
        saved(1, "2027-01-10", 1, 500);

        NetWorthDto worth = netWorth(FEBRUARY);

        assertAmount(300, worth.movedOut());
        assertAmount(50, worth.newlyTracked());
        assertAmount(0, worth.gain());
    }

    @Test
    void testMoneyBetweenAccountsInTheAppIsNoGainWhileOnlyOneSideIsThere() {
        row(everyday, "2026-12-01", 0, 1_000, salary);
        BankAccount travel = account(2, "HUF");
        row(travel, "2026-12-01", 0, 200, salary);
        saved(1, "2027-01-10", 1, 500);
        // it arrives in the next month
        otherSides.put(row(everyday, "2027-02-28", -300, 700, ownTransfer).getId(), new OtherSide(LocalDate.of(2027, 3, 1), false));
        otherSides.put(row(travel, "2027-03-01", 300, 500, ownTransfer).getId(), new OtherSide(LocalDate.of(2027, 2, 28), false));
        // its statement is not uploaded yet
        otherSides.put(row(everyday, "2027-03-20", -40, 660, ownTransfer).getId(), new OtherSide(null, false));
        // both sides in one period need nothing
        otherSides.put(row(everyday, "2027-03-21", -10, 650, ownTransfer).getId(), new OtherSide(LocalDate.of(2027, 3, 22), false));
        row(travel, "2027-03-22", 10, 510, ownTransfer);

        NetWorthDto february = netWorth(FEBRUARY);
        assertAmount(300, february.betweenAccounts());
        assertAmount(0, february.gain());
        assertAmount(0, february.movedOut());

        NetWorthDto march = netWorth(MARCH);
        assertAmount(-260, march.betweenAccounts());
        assertAmount(0, march.gain());
    }

    @Test
    void testAPurchaseSoldBeforeItsFirstSavedDayGainsOnlyTheDifference() {
        row(everyday, "2026-12-01", 0, 10_000, salary);
        row(everyday, "2027-02-05", -1_000, 9_000, investing);
        row(everyday, "2027-03-10", 1_100, 10_100, investing);
        saved(1, "2027-01-10", 1, 500);
        sold(holding(2, "2027-02-05", 100), "2027-03-10", 10, 110);

        assertAmount(0, netWorth(FEBRUARY).gain());
        assertAmount(100, netWorth(MARCH).gain());
    }

    @Test
    void testWhatWasSoldOfAHoldingOwnedAlreadyIsNewlyTrackedToo() {
        row(everyday, "2026-12-01", 0, 10_000, salary);
        row(everyday, "2027-02-10", 40, 10_040, investing);
        row(everyday, "2027-02-11", 50, 10_090, investing);
        saved(1, "2027-01-10", 1, 500);
        // never saved
        sold(holding(2, "2024-02-05", 1), "2027-02-10", 4);
        // the rest of it was saved that night
        sold(holding(3, "2024-02-05", 1), "2027-02-11", 5);
        saved(3, "2027-02-11", 2, 10);

        NetWorthDto worth = netWorth(FEBRUARY);

        assertAmount(40 + 50 + 20, worth.newlyTracked());
        assertAmount(0, worth.gain());
    }

    @Test
    void testASaleBeforeTheFirstSavedDayIsPutBackBeforeIt() {
        row(everyday, "2026-12-01", 0, 10_000, salary);
        row(everyday, "2027-02-20", -1_000, 9_000, investing);
        saved(1, "2027-01-10", 1, 500);
        held(2, "2027-02-20", 100, 6);
        sold(holding(2, "2027-02-20", 100), "2027-03-02", 4);
        saved(2, "2027-03-05", 6, 100);

        assertAmount(1_500, netWorth(FEBRUARY).portfolio());
        assertAmount(0, netWorth(FEBRUARY).gain());
    }

    @Test
    void testAPurchaseWithoutAPriceYetCountsAtItsCostAndNotAsMissing() {
        row(everyday, "2026-12-01", 0, 10_000, salary);
        saved(1, "2027-01-10", 1, 500);
        held(2, "2027-02-20", 100, 10);
        saved(2, "2027-02-20", 10, null);
        saved(2, "2027-03-03", 10, 103);

        NetWorthDto worth = netWorth(FEBRUARY);

        assertAmount(1_500, worth.portfolio());
        assertEquals(0, worth.withoutPrice());
    }

    @Test
    void testCashIsNotKnownBeforeTheBankData() {
        row(everyday, "2027-02-01", 0, 1_000, salary);
        saved(1, "2026-12-10", 1, 500);

        NetWorthDto worth = netWorth(Period.of(YearMonth.of(2027, 1)));

        assertNull(worth.cash());
        assertNull(worth.total());
        assertNull(worth.gain());
        assertAmount(500, worth.portfolio());
    }

    @Test
    void testAnOtpAccountHasItsConfirmedBalances() {
        BankAccount otp = new BankAccount(user, Bank.OTP, "HUF", "Salary", false);
        ReflectionTestUtils.setField(otp, "id", 7L);
        row(otp, "2027-02-10", -200, 0, groceries).setBalanceAfter(null);
        lenient().when(confirmedBalances.of(otp)).thenReturn(new AccountBalances(
                List.of(new AccountBalances.Confirmed(LocalDate.of(2027, 2, 20), true, 1, BigDecimal.valueOf(700))),
                List.of(new AccountBalances.Movement(LocalDate.of(2027, 2, 10), 1, BigDecimal.valueOf(-200)))));
        saved(1, "2027-01-10", 1, 500);

        NetWorthDto worth = netWorth(FEBRUARY);

        assertAmount(700, worth.cash());
        assertAmount(900, worth.newlyTracked());
        assertAmount(-200, worth.gain());
    }

    @Test
    void testShowsAtMostSixMonths() {
        row(everyday, "2026-01-01", 0, 1_000, salary);

        List<MonthWorthDto> months = netWorth(FEBRUARY).months();

        assertEquals(6, months.size());
        assertEquals(YearMonth.of(2026, 9), months.get(0).month());
    }

    @Test
    void testManualHasTheMoneyThatWasSentAndNotSpentYet() {
        row(everyday, "2026-12-01", 0, 10_000, salary);
        row(everyday, "2027-02-05", -1_000, 9_000, investing);
        row(everyday, "2027-03-20", 150, 9_150, investing);
        saved(1, "2027-01-10", 1, 500);
        held(2, "2027-02-10", 70, 7);
        sold(holding(2, "2027-02-10", 70), "2027-03-05", 3, 80);
        saved(2, "2027-02-10", 10, 70);
        saved(2, "2027-03-05", 7, 80);

        NetWorthDto february = netWorth(FEBRUARY);
        assertAmount(300, february.brokerCash());
        assertAmount(9_000 + 500 + 700 + 300, february.total());
        assertAmount(0, february.gain());

        NetWorthDto march = netWorth(MARCH);
        assertAmount(300 + 240 - 150, march.brokerCash());
        assertAmount(100, march.gain());
        assertAmount(0, march.newlyTracked());
    }

    @Test
    void testAPurchaseAfterTheBankDataIsNotInTheBankYet() {
        row(everyday, "2026-12-01", 0, 10_000, salary);
        row(everyday, "2027-02-15", -100, 9_900, investing);
        saved(1, "2027-01-10", 1, 500);
        held(2, "2027-02-20", 100, 10);
        saved(2, "2027-02-20", 10, 100);

        NetWorthDto worth = netWorth(FEBRUARY);

        assertAmount(900, worth.notInBank());
        assertAmount(0, worth.brokerCash());
        assertAmount(9_900 + 500 + 1_000 - 900, worth.total());
        assertAmount(0, worth.gain());
        assertAmount(0, worth.newlyTracked());
    }

    /** The same purchase, after the next statement. */
    @Test
    void testWhatNoTransferPaidForIsNewlyTrackedOnceTheBankDataHasItsDay() {
        row(everyday, "2026-12-01", 0, 10_000, salary);
        row(everyday, "2027-02-15", -100, 9_900, investing);
        row(everyday, "2027-02-20", -50, 9_850, groceries);
        // too late to be for it
        row(everyday, "2027-02-24", -300, 9_550, investing);
        saved(1, "2027-01-10", 1, 500);
        held(2, "2027-02-20", 100, 10);
        saved(2, "2027-02-20", 10, 100);

        NetWorthDto worth = netWorth(FEBRUARY);

        assertAmount(0, worth.notInBank());
        assertAmount(900, worth.newlyTracked());
        assertAmount(300, worth.brokerCash());
        assertAmount(-50, worth.gain());
    }

    @Test
    void testATransferBookedAFewDaysLaterPaysForThePurchase() {
        row(everyday, "2026-12-01", 0, 10_000, salary);
        row(everyday, "2027-03-02", -1_200, 8_800, investing);
        saved(1, "2027-01-10", 1, 500);
        held(2, "2027-02-27", 100, 10);
        saved(2, "2027-02-27", 10, 100);

        NetWorthDto february = netWorth(FEBRUARY);
        assertAmount(1_000, february.notInBank());
        assertAmount(0, february.gain());

        NetWorthDto march = netWorth(MARCH);
        assertAmount(0, march.notInBank());
        assertAmount(200, march.brokerCash());
        assertAmount(0, march.gain());
        assertAmount(0, march.newlyTracked());
    }

    @Test
    void testAPurchasePaidFromOutsideLeavesTheCashOfManualAlone() {
        row(everyday, "2026-12-01", 0, 10_000, salary);
        row(everyday, "2027-02-05", -1_000, 9_000, investing);
        saved(1, "2027-01-10", 1, 500);
        held(2, "2027-02-20", 100, 6).setPaidFromOutside(true);
        PortfolioAsset gone = holding(3, "2027-02-21", 30);
        gone.setPaidFromOutside(true);
        sold(gone, "2027-02-22", 2, 30);
        saved(2, "2027-02-20", 6, 100);

        NetWorthDto worth = netWorth(FEBRUARY);

        assertAmount(1_000 + 60, worth.brokerCash());
        assertAmount(0, worth.notInBank());
        assertAmount(660, worth.newlyTracked());
        assertAmount(0, worth.gain());
    }

    @Test
    void testMoneySentToIbkrIsOnTheWay() {
        row(everyday, "2026-12-01", 0, 10_000, salary);
        row(everyday, "2027-01-20", -1_000, 9_000, investing).setInvestedIn(InvestmentAccount.IBKR);
        row(everyday, "2027-02-05", 300, 9_300, investing).setInvestedIn(InvestmentAccount.IBKR);
        // the user has not said where it went
        row(everyday, "2027-02-06", -50, 9_250, investing).setInvestedIn(null);
        saved(1, "2027-01-10", 1, 500);

        NetWorthDto worth = netWorth(FEBRUARY);

        assertAmount(750, worth.onTheWay());
        assertAmount(0, worth.brokerCash());
        assertAmount(9_250 + 500 + 750, worth.total());
        assertAmount(0, worth.gain());
    }

    @Test
    void testMoreMoneyBackThanWasSentIsNewlyTracked() {
        row(everyday, "2026-12-01", 0, 10_000, salary);
        row(everyday, "2027-02-05", 300, 10_300, investing).setInvestedIn(InvestmentAccount.IBKR);
        row(everyday, "2027-02-06", 40, 10_340, investing);
        saved(1, "2027-01-10", 1, 500);

        NetWorthDto worth = netWorth(FEBRUARY);

        assertAmount(340, worth.newlyTracked());
        assertAmount(0, worth.onTheWay());
        assertAmount(0, worth.brokerCash());
        assertAmount(0, worth.gain());
    }

    @Test
    void testPurchasesBeforeTheFirstSavedDayUseUpTheCashOfManualToo() {
        row(everyday, "2026-12-01", 0, 10_000, salary);
        row(everyday, "2026-12-05", -1_000, 9_000, investing);
        held(1, "2026-12-06", 400, 2);
        saved(1, "2027-01-10", 2, 500);

        NetWorthDto worth = netWorth(FEBRUARY);

        assertAmount(200, worth.brokerCash());
        assertAmount(0, worth.gain());
        assertEquals(List.of("2026-12 null", "2027-01 200.00", "2027-02 200.00"),
                worth.months().stream().map(one -> one.month() + " " + one.inTransit()).toList());
    }

    @Test
    void testAPurchaseCountsAtOnceAndNotOnlyFromTheNextSavedDay() {
        row(everyday, "2026-12-01", 0, 10_000, salary);
        saved(1, "2027-01-10", 1, 500);
        held(2, TODAY.toString(), 100, 10);

        NetWorthDto worth = netWorth(Period.of(YearMonth.from(TODAY)));

        assertAmount(1_000, worth.notInBank());
        assertAmount(1_500, worth.portfolio());
        assertAmount(10_500, worth.total());
        assertAmount(0, worth.gain());
    }

    @Test
    void testAPurchaseWaitsForTheAccountThatInvestmentsArePaidFrom() {
        row(everyday, "2026-12-01", 0, 10_000, salary);
        row(everyday, "2027-01-31", -10, 9_990, investing);
        BankAccount travel = account(2, "HUF");
        row(travel, "2026-12-01", 0, 100, salary);
        row(travel, "2027-02-28", -1, 99, groceries);
        saved(1, "2027-01-10", 1, 500);
        held(2, "2027-02-10", 100, 10);
        saved(2, "2027-02-10", 10, 100);

        NetWorthDto worth = netWorth(FEBRUARY);

        assertAmount(990, worth.notInBank());
        assertAmount(0, worth.newlyTracked());
    }

    @Test
    void testAPurchaseAtTheEndOfTheBankDataCanStillBeBooked() {
        row(everyday, "2026-12-01", 0, 10_000, salary);
        row(everyday, "2027-02-28", -5, 9_995, groceries);
        saved(1, "2027-01-10", 1, 500);
        held(2, "2027-02-27", 100, 10);
        saved(2, "2027-02-27", 10, 100);

        NetWorthDto worth = netWorth(FEBRUARY);

        assertAmount(1_000, worth.notInBank());
        assertAmount(0, worth.newlyTracked());
    }

    @Test
    void testTheCashOfManualIsInDollars() {
        row(everyday, "2026-12-01", 0, 10_000, salary);
        saved(1, "2027-01-10", 1, 500);
        // a dollar is worth 20 in February and 30 in March
        lenient().when(exchangeRates.between(any(), any(), any())).thenReturn((from, to, day) -> Optional.of(new DayRate(
                BigDecimal.valueOf(from.equals(to) ? 1 : day.getMonthValue() * 10L), day)));
        sold(holding(1, null, 1), "2027-02-10", 1, 1_000);
        held(2, "2027-03-10", 1_000, 1);
        saved(2, "2027-03-10", 1, 1_000);

        assertAmount(20_000, netWorth(FEBRUARY).brokerCash());
        NetWorthDto march = netWorth(MARCH);
        assertAmount(0, march.brokerCash());
        assertAmount(0, march.notInBank());
        assertAmount(0, march.newlyTracked());
        assertAmount(10_000, march.gain());
    }

    @Test
    void testASaleBeforeTheBankDataStaysInManual() {
        row(everyday, "2027-03-01", 0, 1_000, salary);
        saved(1, "2027-01-10", 1, 500);
        saved(1, "2027-01-31", 1, 500);
        sold(holding(1, "2026-12-01", 80), "2027-02-01", 1, 500);

        NetWorthDto worth = netWorth(new Period(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 3, 31)));

        assertAmount(500, worth.brokerCash());
        assertAmount(0, worth.gain());
    }

    @Test
    void testATransferRightAfterTheBankDataStartsPaysForThePurchaseBefore() {
        row(everyday, "2026-12-01", 0, 10_000, salary);
        row(everyday, "2026-12-02", -1_000, 9_000, investing);
        held(1, "2026-11-30", 100, 10);
        saved(1, "2027-01-10", 10, 100);

        assertAmount(0, netWorth(FEBRUARY).brokerCash());
    }

    @Test
    void testAPurchaseFromBeforeTheFirstSavedDayThatIsEnteredLaterCountsAtItsCostUntilThen() {
        row(everyday, "2026-12-01", 0, 10_000, salary);
        row(everyday, "2027-01-05", -1_000, 9_000, investing);
        saved(1, "2027-01-10", 1, 500);
        held(2, "2027-01-06", 100, 7);
        sold(holding(2, "2027-01-06", 100), "2027-02-09", 3, 120);
        saved(2, "2027-02-10", 7, 130);
        saved(2, "2027-02-28", 7, 131);

        assertAmount(9_000 + 500 + 1_000, netWorth(Period.of(YearMonth.of(2027, 1))).total());
        NetWorthDto february = netWorth(FEBRUARY);
        // it was worth more when it was added, and that is no gain of this month
        assertAmount(3 * 20 + 7 * 30, february.newlyTracked());
        assertAmount(7, february.gain());
    }

    @Test
    void testIsNotKnownIfInvestedMoneyCannotBeConverted() {
        row(everyday, "2026-12-01", 0, 1_000, salary);
        BankAccount euros = account(2, "EUR");
        row(euros, "2026-12-01", 0, 0, salary);
        row(euros, "2026-12-05", 0, 0, salary);
        row(everyday, "2026-12-06", -5, 995, investing);
        saved(1, "2027-01-10", 1, 500);
        LocalDate first = LocalDate.of(2027, 1, 1);
        lenient().when(exchangeRates.between(any(), any(), any())).thenReturn((from, to, day) ->
                from.equals(to) || !day.isBefore(first) ? Optional.of(new DayRate(BigDecimal.ONE, day)) : Optional.empty());

        NetWorthDto worth = netWorth(FEBRUARY);

        assertAmount(500, worth.portfolio());
        assertNull(worth.brokerCash());
        assertNull(worth.total());
        assertNull(worth.gain());
    }

    @Test
    void testTheOrderOfEntryDoesNotMatter() {
        row(everyday, "2026-12-01", 0, 10_000, salary);
        row(everyday, "2027-02-05", -500, 9_500, investing);
        row(everyday, "2027-02-08", -400, 9_100, investing);
        row(everyday, "2027-02-21", 100, 9_200, investing);
        saved(1, "2027-01-10", 1, 500);
        held(2, "2027-02-06", 100, 7);
        held(3, "2027-02-06", 50, 3);
        sold(holding(4, "2027-02-07", 10), "2027-02-20", 5, 30);
        NetWorthDto before = netWorth(FEBRUARY);

        Collections.reverse(held);
        when(transactions.findInvested(any())).thenReturn(rows.get(everyday).stream().filter(row -> row.getCategory() == investing)
                .sorted(Comparator.comparing(BankTransaction::getId).reversed()).toList());

        assertEquals(before, netWorth(FEBRUARY));
        // 500 + 400 - 700 - 150 - 50 + 150 - 100
        assertAmount(50, before.brokerCash());
        assertAmount(0, before.newlyTracked());
    }

    @Test
    void testEachEndIsConvertedAtTheRateOfItsOwnDay() {
        BankAccount euros = account(2, "EUR");
        row(euros, "2026-12-01", 0, 10, salary);
        saved(1, "2027-01-10", 1, 2);
        lenient().when(exchangeRates.between(any(), any(), any())).thenReturn((from, to, day) -> Optional.of(new DayRate(
                BigDecimal.valueOf(from.equals("EUR") ? 390 + day.getMonthValue() * 5L : 300 + day.getMonthValue() * 10L), day)));

        NetWorthDto worth = netWorth(FEBRUARY);

        assertAmount(4_000, worth.cash());
        assertAmount(640, worth.portfolio());
        assertAmount(50 + 20, worth.gain());
    }

    @Test
    void testIsPerMonthSplitIntoCashAndPortfolio() {
        row(everyday, "2026-12-02", 0, 1_000, salary);
        row(everyday, "2027-01-15", 500, 1_500, salary);
        saved(1, "2027-01-10", 1, 500);
        saved(1, "2027-02-10", 1, 600);

        List<MonthWorthDto> months = netWorth(FEBRUARY).months();

        assertEquals(List.of("2026-12 1000.00 null", "2027-01 1500.00 500.00", "2027-02 1500.00 600.00"),
                months.stream().map(one -> one.month() + " " + one.cash() + " " + one.portfolio()).toList());
        // the statement ends in January
        assertEquals(List.of(true, false, false), months.stream().map(MonthWorthDto::complete).toList());
    }

    @Test
    void testTheCurrentMonthGoesUntilToday() {
        row(everyday, "2027-03-05", 0, 1_000, salary);
        saved(1, "2027-01-10", 1, 500);

        assertEquals(TODAY, netWorth(Period.of(YearMonth.of(2027, 4))).day());
    }

    @Test
    void testAHoldingThatNeverHadAPriceIsCountedApart() {
        row(everyday, "2026-12-01", 0, 1_000, salary);
        saved(1, "2027-01-10", 1, 500);
        saved(2, "2027-01-10", 3, null);

        NetWorthDto worth = netWorth(FEBRUARY);

        assertEquals(1, worth.withoutPrice());
        assertAmount(500, worth.portfolio());
    }

    @Test
    void testIsNotKnownWithoutAnExchangeRate() {
        row(everyday, "2026-12-01", 0, 1_000, salary);
        saved(1, "2027-01-10", 1, 500);
        lenient().when(exchangeRates.between(any(), any(), any())).thenReturn((from, to, day) ->
                from.equals(to) ? Optional.of(new DayRate(BigDecimal.ONE, day)) : Optional.empty());

        NetWorthDto worth = netWorth(FEBRUARY);

        assertAmount(1_000, worth.cash());
        assertNull(worth.portfolio());
        assertNull(worth.total());
        assertNull(worth.gain());
    }

    @Test
    void testSaysHowOldTheRateIs() {
        row(everyday, "2026-12-01", 0, 1_000, salary);
        saved(1, "2027-01-10", 1, 500);
        LocalDate last = LocalDate.of(2027, 2, 20);
        lenient().when(exchangeRates.between(any(), any(), any())).thenReturn((from, to, day) ->
                Optional.of(new DayRate(BigDecimal.ONE, from.equals(to) || day.isBefore(last) ? day : last)));

        assertEquals(last, netWorth(FEBRUARY).oldRateDay());
        assertNull(netWorth(Period.of(YearMonth.of(2027, 1))).oldRateDay());
    }

    @Test
    void testTheRunwayIsCashByTheAverageMoneyOutOfTheFullMonths() {
        row(everyday, "2026-12-01", 0, 3_000, salary);
        row(everyday, "2026-12-10", -400, 2_600, groceries);
        row(everyday, "2027-01-10", -600, 2_000, groceries);
        row(everyday, "2027-02-10", -300, 1_700, investing);

        NetWorthDto worth = netWorth(FEBRUARY, YearMonth.of(2026, 12), YearMonth.of(2027, 1));

        assertEquals(new BigDecimal("3.4"), worth.runway().months());
        assertEquals(2, worth.runway().fullMonths());
        assertNull(netWorth(FEBRUARY).runway());
        // nothing was spent
        assertNull(netWorth(FEBRUARY, YearMonth.of(2027, 2)).runway());
    }

    /** The money really came or went, only the runway is about what is usual. */
    @Test
    void testExcludedTransactionsLeaveEverythingButTheRunwayAsItWas() {
        row(everyday, "2026-12-01", 0, 3_000, salary);
        row(everyday, "2026-12-10", -400, 2_600, groceries);
        row(everyday, "2027-01-10", -600, 2_000, groceries);
        row(everyday, "2027-02-10", -300, 1_700, investing);
        otherSides.put(row(everyday, "2027-02-11", -100, 1_600, ownTransfer).getId(), new OtherSide(null, true));
        otherSides.put(row(everyday, "2027-02-12", -50, 1_550, ownTransfer).getId(), new OtherSide(null, false));
        YearMonth[] fullMonths = {YearMonth.of(2026, 12), YearMonth.of(2027, 1)};
        NetWorthDto before = netWorth(FEBRUARY, fullMonths);
        assertTrue(before.marketGainsMissing());
        assertAmount(0, before.gain());

        rows.get(everyday).stream().skip(2).forEach(row -> row.setExcluded(true));
        NetWorthDto after = netWorth(FEBRUARY, fullMonths);

        assertEquals(before.gain(), after.gain());
        assertEquals(before.cash(), after.cash());
        assertEquals(before.movedOut(), after.movedOut());
        assertEquals(before.betweenAccounts(), after.betweenAccounts());
        assertEquals(before.months(), after.months());
        // 1,550 at 200 a month instead of 500
        assertEquals(new BigDecimal("7.8"), after.runway().months());

        saved(1, "2027-01-01", 1, 500);
        NetWorthDto tracked = netWorth(FEBRUARY);
        rows.get(everyday).forEach(row -> row.setExcluded(false));
        assertEquals(netWorth(FEBRUARY), tracked);
        assertAmount(300, tracked.brokerCash());
    }

    @Test
    void testPocketsAreCash() {
        row(everyday, "2026-12-01", 0, 1_000, salary);
        BankTransaction pocket = row(everyday, "2027-02-05", 20, 220, salary);
        pocket.setInPockets(true);

        NetWorthDto worth = netWorth(FEBRUARY);

        assertAmount(1_220, worth.cash());
        // the pocket had 200 before its first row
        assertAmount(20, worth.gain());
    }
}
