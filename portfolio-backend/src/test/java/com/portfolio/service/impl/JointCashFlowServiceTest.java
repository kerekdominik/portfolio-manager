package com.portfolio.service.impl;

import com.portfolio.dto.CashFlowDto;
import com.portfolio.dto.CashFlowDto.BalanceDto;
import com.portfolio.dto.CashFlowDto.CategoryAmountDto;
import com.portfolio.dto.CashFlowDto.ContributionsDto;
import com.portfolio.dto.statement.TransferPairDto;
import com.portfolio.dto.statement.TransferPairDto.PairType;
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
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JointCashFlowServiceTest {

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
    private BankTransactionService bankTransactions;

    private final User user = User.builder().id(1).build();
    private final BankAccount everyday = account(1, "HUF", false);
    private final BankAccount ours = account(2, "HUF", true);
    private final BankAccount ourEuros = account(3, "EUR", true);
    private JointCashFlowService service;
    private long lastId;

    private BankAccount account(long id, String currency, boolean joint) {
        BankAccount account = new BankAccount(user, Bank.REVOLUT, currency, "Account " + id, joint);
        ReflectionTestUtils.setField(account, "id", id);
        return account;
    }

    private static Category category(StandardCategory standard) {
        Category category = new Category(standard);
        category.setId(10L + standard.ordinal());
        return category;
    }

    private BankTransaction transaction(TransactionKind kind, String day, String amount, StandardCategory category) {
        return transaction(ours, kind, day, amount, category);
    }

    private BankTransaction transaction(BankAccount account, TransactionKind kind, String day, String amount, StandardCategory category) {
        BankTransaction transaction = new BankTransaction(statement(account, day, day), "fingerprint");
        transaction.setId(++lastId);
        transaction.setKind(kind);
        transaction.setCompletedAt(LocalDate.parse(day).atTime(12, 0));
        transaction.setAmount(new BigDecimal(amount));
        transaction.setFee(BigDecimal.ZERO);
        transaction.setCategory(category == null ? null : category(category));
        return transaction;
    }

    private static StatementImport statement(BankAccount account, String first, String last) {
        return new StatementImport(account, Instant.EPOCH, LocalDate.parse(first), LocalDate.parse(last), 1);
    }

    @BeforeEach
    void setUp() {
        user.setMainCurrency(MainCurrency.HUF);
        CashFlowSource source = new CashFlowSource(accounts, transactions, imports, confirmedBalances, ownTransfers, exchangeRates,
                Clock.fixed(Instant.parse("2026-12-15T12:00:00Z"), ZoneOffset.UTC));
        service = new JointCashFlowService(source, new CashFlowService(source, mock(NetWorthService.class), Mappers.getMapper(CategoryMapper.class),
                Mappers.getMapper(BankMapper.class)), bankTransactions, exchangeRates);
        lenient().when(accounts.findByUserOrderById(user)).thenReturn(List.of(everyday, ours, ourEuros));
        lenient().when(exchangeRates.between(any(), any(), any())).thenReturn((from, to, day) ->
                from.equals(to) ? Optional.of(new DayRate(BigDecimal.ONE, day)) : Optional.empty());
        lenient().when(ownTransfers.categoryOf(PairType.OWN_TRANSFER)).thenReturn(category(StandardCategory.OWN_TRANSFER));
    }

    private CashFlowDto november(BankTransaction... found) {
        when(transactions.findCompletedBetween(any(), any(), any())).thenReturn(List.of(found));
        return service.cashFlow(user, FIRST, LAST, null);
    }

    private static ContributionsDto contributions(String byUser, String byOthers) {
        return new ContributionsDto(new BigDecimal(byUser), new BigDecimal(byOthers));
    }

    private static TransferPairDto pair(PairType type) {
        return new TransferPairDto(type, "Other", FIRST, 99L, null);
    }

    @Test
    void testAPairWithTheUsersOwnAccountIsTheirContributionWhateverItsCategory() {
        BankTransaction paidIn = transaction(TransactionKind.TRANSFER, "2026-11-02", "900", StandardCategory.SALARY);
        BankTransaction back = transaction(TransactionKind.TRANSFER, "2026-11-03", "-1000", StandardCategory.OTHER);
        when(ownTransfers.pairsOf(user)).thenReturn(Map.of(paidIn.getId(), pair(PairType.CONTRIBUTION), back.getId(), pair(PairType.CONTRIBUTION)));

        CashFlowDto flow = november(paidIn, back);

        // more went back than they paid in
        assertEquals(contributions("-100.00", "0.00"), flow.contributions());
        assertEquals(new BigDecimal("-100.00"), flow.moneyIn());
        assertEquals(List.of(), flow.income());
        assertEquals(List.of(), flow.spending());
        assertNull(flow.savingsRate());
    }

    @Test
    void testMoneyInWithoutAPairOrACategoryIsPaidInByOthers() {
        CashFlowDto flow = november(transaction(TransactionKind.TRANSFER, "2026-11-02", "100", null),
                transaction(TransactionKind.CASH, "2026-11-03", "10", null),
                // what the user calls a transfer or their joint account is still money paid in
                transaction(TransactionKind.TRANSFER, "2026-11-04", "1", StandardCategory.OWN_TRANSFER),
                transaction(TransactionKind.TRANSFER, "2026-11-04", "2", StandardCategory.JOINT_ACCOUNT));

        assertEquals(contributions("0.00", "113.00"), flow.contributions());
        assertEquals(0, flow.withoutCategory());
    }

    @Test
    void testAMarkMakesItAContributionOfTheUser() {
        BankTransaction marked = transaction(TransactionKind.TRANSFER, "2026-11-02", "100", null);
        marked.setPaidByUser(true);

        assertEquals(contributions("100.00", "0.00"), november(marked).contributions());
    }

    @Test
    void testIncomeRefundsAndInterestAreNoContributions() {
        CashFlowDto flow = november(transaction(TransactionKind.TRANSFER, "2026-11-02", "100", StandardCategory.SALARY),
                transaction(TransactionKind.TRANSFER, "2026-11-03", "20", StandardCategory.GROCERIES),
                transaction(TransactionKind.INTEREST, "2026-11-04", "3", null), transaction(TransactionKind.CARD, "2026-11-04", "4", null));

        assertEquals(contributions("0.00", "0.00"), flow.contributions());
        assertEquals(new BigDecimal("100.00"), flow.moneyIn());
        assertEquals(new BigDecimal("-20.00"), flow.moneyOut());
        assertEquals(2, flow.withoutCategory());
        assertEquals(new BigDecimal("7.00"), flow.uncategorisedIn());
    }

    @Test
    void testMoneyOutIsSpendingAlsoIfItWasInvestedButNotIfItWentToAnotherAccountOfTheUser() {
        CashFlowDto flow = november(transaction(TransactionKind.TRANSFER, "2026-11-02", "-100", StandardCategory.HOUSING),
                transaction(TransactionKind.TRANSFER, "2026-11-03", "-50", StandardCategory.INVESTING),
                transaction(TransactionKind.TRANSFER, "2026-11-04", "-30", StandardCategory.OWN_TRANSFER),
                transaction(TransactionKind.TRANSFER, "2026-11-05", "-7", null));

        assertEquals(List.of(StandardCategory.HOUSING, StandardCategory.INVESTING), flow.spending().stream().map(CategoryAmountDto::standard).toList());
        assertEquals(new BigDecimal("150.00"), flow.moneyOut());
        assertEquals(new BigDecimal("0.00"), flow.invested());
        assertEquals(contributions("-30.00", "0.00"), flow.contributions());
        assertEquals(1, flow.withoutCategory());
    }

    @Test
    void testAnExchangeBetweenJointAccountsAndAMoveToAPocketCountOnlyWithTheirFees() {
        BankTransaction sold = transaction(TransactionKind.EXCHANGE, "2026-11-02", "-4000", StandardCategory.OWN_TRANSFER);
        sold.setFee(new BigDecimal("5"));
        BankTransaction bought = transaction(ourEuros, TransactionKind.EXCHANGE, "2026-11-02", "10", StandardCategory.OWN_TRANSFER);
        BankTransaction moved = transaction(TransactionKind.TRANSFER, "2026-11-03", "200", null);
        moved.setFee(new BigDecimal("2"));
        when(ownTransfers.pairsOf(user)).thenReturn(Map.of(sold.getId(), pair(PairType.OWN_TRANSFER), bought.getId(), pair(PairType.OWN_TRANSFER)));
        when(transactions.findMoves(List.of(moved))).thenReturn(Set.of(moved.getId()));

        CashFlowDto flow = november(sold, bought, moved);

        assertEquals(contributions("0.00", "0.00"), flow.contributions());
        assertEquals(new BigDecimal("0.00"), flow.moneyIn());
        assertEquals(new BigDecimal("7.00"), flow.moneyOut());
        assertEquals(0, flow.withoutRate());
    }

    @Test
    void testWhatSomeoneElsePutIntoAPocketIsPaidInByOthers() {
        BankTransaction added = transaction(TransactionKind.TRANSFER, "2026-11-02", "300", null);
        added.setInPockets(true);
        added.setMadeByOther(true);

        assertEquals(contributions("0.00", "300.00"), november(added).contributions());
    }

    @Test
    void testAContributionWithoutARateIsInNoFigure() {
        CashFlowDto flow = november(transaction(ourEuros, TransactionKind.TRANSFER, "2026-11-02", "300", null));

        assertEquals(contributions("0.00", "0.00"), flow.contributions());
        assertEquals(1, flow.withoutRate());
    }

    @Test
    void testGivesTheContributionsOfEachOfTheLastMonths() {
        when(imports.findByUser(user)).thenReturn(List.of(statement(ours, "2026-10-01", "2026-11-10"), statement(ourEuros, "2026-10-01", "2026-12-14")));

        CashFlowDto flow = november(transaction(TransactionKind.TRANSFER, "2026-10-02", "40", null),
                transaction(TransactionKind.TRANSFER, "2026-11-02", "60", null));

        assertEquals(List.of(contributions("0.00", "40.00"), contributions("0.00", "60.00")),
                flow.months().stream().map(CashFlowDto.MonthDto::contributions).toList());
        assertEquals(List.of(true, false), flow.months().stream().map(CashFlowDto.MonthDto::complete).toList());
    }

    @Test
    void testIsNotThereWithoutAJointAccount() {
        when(accounts.findByUserOrderById(user)).thenReturn(List.of(everyday));

        assertThrows(NotFoundException.class, () -> service.cashFlow(user, FIRST, LAST, null));
    }

    private BalanceDto balance() {
        return service.cashFlow(user, FIRST, LAST, null).balance();
    }

    @Test
    void testAddsUpTheBalancesOnlyIfAllAreKnown() {
        LocalDate day = LocalDate.of(2026, 11, 20);
        when(imports.findByUser(user)).thenReturn(List.of(statement(ours, "2026-11-01", "2026-11-10"), statement(ourEuros, "2026-11-01", "2026-11-20")));
        when(bankTransactions.balance(ours)).thenReturn(new BigDecimal("500"));
        when(bankTransactions.balance(ourEuros)).thenReturn(new BigDecimal("2.5"));
        when(exchangeRates.rate("HUF", "HUF", LocalDate.of(2026, 11, 10))).thenReturn(Optional.of(new DayRate(BigDecimal.ONE, FIRST)));
        when(exchangeRates.rate("EUR", "HUF", day)).thenReturn(Optional.of(new DayRate(new BigDecimal("400.123"), day)));

        BalanceDto known = balance();
        assertEquals(new BigDecimal("1500.31"), known.amount());
        assertEquals(new BigDecimal("2.5"), known.accounts().get(1).amount());
        assertEquals(new BigDecimal("1000.31"), known.accounts().get(1).converted());
        assertEquals(day, known.accounts().get(1).day());

        when(exchangeRates.rate("EUR", "HUF", day)).thenReturn(Optional.empty());
        assertNull(balance().amount());
        assertEquals(new BigDecimal("2.5"), balance().accounts().get(1).amount());

        // an account at OTP without a confirmed balance
        when(bankTransactions.balance(ourEuros)).thenReturn(null);
        assertNull(balance().amount());
        assertNull(balance().accounts().get(1).converted());
    }

    @Test
    void testAnAccountWithoutAStatementHasNoBalance() {
        assertNull(balance().amount());

        when(imports.findByUser(user)).thenReturn(List.of(statement(ours, "2026-11-01", "2026-11-10")));
        when(bankTransactions.balance(ours)).thenReturn(new BigDecimal("500"));
        when(exchangeRates.rate(any(), any(), any())).thenReturn(Optional.of(new DayRate(BigDecimal.ONE, FIRST)));
        assertEquals(new BigDecimal("500.00"), balance().amount());
        assertNull(balance().accounts().get(1).day());
    }

    private BankTransaction inSubcategoryOf(StandardCategory parent, String amount) {
        BankTransaction transaction = transaction(TransactionKind.TRANSFER, "2026-11-05", amount, null);
        Category whole = category(parent);
        Category subcategory = new Category(user, "Part", whole.getType(), false);
        subcategory.setId(100L + parent.ordinal());
        subcategory.setParent(whole);
        transaction.setCategory(subcategory);
        return transaction;
    }

    @Test
    void testASubcategoryCountsOnAJointAccountLikeItsCategory() {
        CashFlowDto flow = november(
                // paid in by others, whatever part of these it is called
                inSubcategoryOf(StandardCategory.JOINT_ACCOUNT, "2"), inSubcategoryOf(StandardCategory.OWN_TRANSFER, "10"),
                // went back to the user
                inSubcategoryOf(StandardCategory.OWN_TRANSFER, "-30"),
                inSubcategoryOf(StandardCategory.SALARY, "100"), inSubcategoryOf(StandardCategory.GROCERIES, "20"),
                inSubcategoryOf(StandardCategory.INVESTING, "-50"));

        assertEquals(contributions("-30.00", "12.00"), flow.contributions());
        assertEquals(List.of("SALARY 100.00 0.00"), flow.income().stream().map(one -> one.standard() + " " + one.amount() + " " + one.own()).toList());
        assertEquals(List.of("INVESTING 50.00 0.00", "GROCERIES -20.00 0.00"),
                flow.spending().stream().map(one -> one.standard() + " " + one.amount() + " " + one.own()).toList());
        assertEquals(new BigDecimal("30.00"), flow.moneyOut());
        assertEquals(new BigDecimal("0.00"), flow.invested());
    }
}
