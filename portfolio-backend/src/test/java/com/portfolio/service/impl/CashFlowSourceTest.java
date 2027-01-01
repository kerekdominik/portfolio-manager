package com.portfolio.service.impl;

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
import com.portfolio.repository.BankAccountRepository;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.ConfirmedBalanceRepository;
import com.portfolio.repository.StatementImportRepository;
import com.portfolio.service.impl.CashFlowEntries.OtherSide;
import com.portfolio.service.impl.CashFlowEntries.Period;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CashFlowSourceTest {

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

    private final User user = User.builder().id(1).build();
    private final BankAccount everyday = account(1, "HUF", false);
    private final BankAccount euros = account(2, "EUR", false);
    private final BankAccount ours = account(3, "HUF", true);
    private CashFlowSource source;

    private BankAccount account(long id, String currency, boolean joint) {
        BankAccount account = new BankAccount(user, Bank.REVOLUT, currency, "Account " + id, joint);
        ReflectionTestUtils.setField(account, "id", id);
        return account;
    }

    private static StatementImport statement(BankAccount account, String first, String last) {
        return new StatementImport(account, Instant.EPOCH, LocalDate.parse(first), LocalDate.parse(last), 1);
    }

    private static Category category(long id, StandardCategory standard) {
        Category category = new Category(standard);
        category.setId(id);
        return category;
    }

    private BankTransaction transaction(long id, String fee, Category category) {
        BankTransaction transaction = new BankTransaction(statement(everyday, "2026-11-05", "2026-11-05"), "fingerprint");
        transaction.setId(id);
        transaction.setCompletedAt(FIRST.atTime(12, 0));
        transaction.setAmount(BigDecimal.ONE);
        transaction.setFee(new BigDecimal(fee));
        transaction.setCategory(category);
        return transaction;
    }

    @BeforeEach
    void setUp() {
        user.setMainCurrency(MainCurrency.HUF);
        source = new CashFlowSource(accounts, transactions, imports, confirmedBalances, ownTransfers, exchangeRates,
                Clock.fixed(Instant.parse("2026-12-15T12:00:00Z"), ZoneOffset.UTC));
        lenient().when(accounts.findByUserOrderById(user)).thenReturn(List.of(everyday, euros, ours));
    }

    @Test
    void testChoosesThePersonalAccountsOrOneOfThem() {
        CashFlowData all = source.load(user, FIRST, LAST, null);
        assertEquals(List.of(everyday, euros), all.chosen());
        verify(exchangeRates).between(Set.of("HUF", "EUR"), FIRST, LAST);

        CashFlowData one = source.load(user, FIRST, LAST, 2L);
        assertEquals(List.of(euros), one.chosen());
        assertEquals(List.of(everyday, euros), one.personal());

        assertThrows(NotFoundException.class, () -> source.load(user, FIRST, LAST, 3L));
        assertThrows(NotFoundException.class, () -> source.load(user, FIRST, LAST, 99L));
    }

    @ParameterizedTest
    @CsvSource({"2026-11-02,2026-11-01", "2026-11-02,", ",2026-11-02", "1999-12-31,2026-11-01", "2026-11-01,2028-01-01"})
    void testRefusesDaysThatMakeNoSense(LocalDate from, LocalDate to) {
        assertThrows(ResponseStatusException.class, () -> source.load(user, from, to, null));
        verifyNoInteractions(transactions);
    }

    @Test
    void testLoadsTheMonthsShownAndComparedWithThePeriod() {
        when(imports.findByUser(user)).thenReturn(List.of(statement(everyday, "2026-01-05", "2026-11-20")));

        CashFlowData data = source.load(user, null, null, null);

        assertEquals(new Period(FIRST, LAST), data.period());
        assertEquals(6, data.shown().size());
        assertEquals(YearMonth.of(2026, 6), data.shown().get(0));
        assertEquals(List.of(YearMonth.of(2026, 8), YearMonth.of(2026, 9), YearMonth.of(2026, 10)), data.compared());
        assertTrue(data.isComplete(YearMonth.of(2026, 10)));
        assertFalse(data.isComplete(YearMonth.of(2026, 11)));
        // November is not over in the data, so the last six full ones start a month earlier
        assertEquals(YearMonth.of(2026, 5), data.fullMonths().get(0));
        assertEquals(YearMonth.of(2026, 10), data.fullMonths().get(5));
        assertEquals(List.of(), source.load(user, null, null, 1L).fullMonths());
        verify(transactions).findCompletedBetween(List.of(everyday, euros), LocalDate.of(2026, 5, 1).atStartOfDay(),
                LocalDate.of(2026, 12, 1).atStartOfDay());

        assertEquals(List.of(), source.load(user, FIRST, LAST.minusDays(1), null).compared());
    }

    @Test
    void testAPairAndAMoveToAPocketGoBeforeTheCategory() {
        Category groceries = category(11, StandardCategory.GROCERIES);
        Category ownTransfer = category(13, StandardCategory.OWN_TRANSFER);
        Category jointAccount = category(14, StandardCategory.JOINT_ACCOUNT);
        BankTransaction paired = transaction(1, "0", groceries);
        BankTransaction move = transaction(2, "3", null);
        BankTransaction plain = transaction(3, "0", groceries);
        BankTransaction without = transaction(4, "0", null);
        when(transactions.findCompletedBetween(any(), any(), any())).thenReturn(List.of(paired, move, plain, without));
        when(transactions.findMoves(List.of(move))).thenReturn(Set.of(2L));
        when(ownTransfers.pairsOf(user)).thenReturn(Map.of(1L, new TransferPairDto(PairType.JOINT_ACCOUNT, "Ours", FIRST, 99L, null)));
        when(ownTransfers.categoryOf(PairType.JOINT_ACCOUNT)).thenReturn(jointAccount);
        when(ownTransfers.categoryOf(PairType.OWN_TRANSFER)).thenReturn(ownTransfer);

        assertEquals(Map.of(1L, jointAccount, 2L, ownTransfer, 3L, groceries), source.load(user, FIRST, LAST, null).entries().categories());
    }

    @Test
    void testAnOwnTransferIsOutsideWhenNoAccountInTheAppCanHaveItsOtherSide() {
        Category ownTransfer = category(13, StandardCategory.OWN_TRANSFER);
        BankTransaction transfer = transaction(1, "0", ownTransfer);
        transfer.setKind(TransactionKind.TRANSFER);
        transfer.setStartedAt(FIRST.atTime(12, 0));
        BankTransaction groceries = transaction(2, "0", category(11, StandardCategory.GROCERIES));
        when(transactions.findCompletedBetween(any(), any(), any())).thenReturn(List.of(transfer, groceries));

        assertEquals(Map.of(1L, new OtherSide(null, true)), source.load(user, FIRST, LAST, null).entries().ownTransfers());

        // the joint account is in forints too, and its statement can still come
        when(imports.findByUser(user)).thenReturn(List.of(statement(ours, "2026-10-01", "2026-10-31")));
        assertEquals(Map.of(1L, new OtherSide(null, false)), source.load(user, FIRST, LAST, null).entries().ownTransfers());

        when(ownTransfers.pairsOf(user)).thenReturn(Map.of(1L, new TransferPairDto(PairType.OWN_TRANSFER, "Euros", LAST, 99L, null)));
        when(ownTransfers.categoryOf(PairType.OWN_TRANSFER)).thenReturn(ownTransfer);
        assertEquals(Map.of(1L, new OtherSide(LAST, false)), source.load(user, FIRST, LAST, null).entries().ownTransfers());
    }
}
