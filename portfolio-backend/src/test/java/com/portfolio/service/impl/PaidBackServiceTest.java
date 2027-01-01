package com.portfolio.service.impl;

import com.portfolio.dto.statement.BillPaymentDto;
import com.portfolio.dto.statement.TransactionDto;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.Bank;
import com.portfolio.entity.enums.StandardCategory;
import com.portfolio.entity.enums.TransactionKind;
import com.portfolio.mapper.BankMapper;
import com.portfolio.repository.BankAccountRepository;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mapstruct.factory.Mappers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaidBackServiceTest {

    private static final LocalDateTime RECEIVED = LocalDateTime.of(2026, 12, 9, 12, 0);

    @Mock
    private UserRepository users;
    @Mock
    private BankAccountRepository accounts;
    @Mock
    private BankTransactionRepository transactions;
    @Mock
    private OwnTransferService ownTransfers;
    @Mock
    private CategoryRuleService categoryRules;
    @Spy
    private BankMapper mapper = Mappers.getMapper(BankMapper.class);
    @InjectMocks
    private PaidBackService service;

    private final User user = User.builder().id(1).build();
    private final BankAccount everyday = account(1, Bank.REVOLUT, "HUF");
    private long lastId;

    private BankAccount account(long id, Bank bank, String currency) {
        BankAccount account = new BankAccount(user, bank, currency, "Account " + id, false);
        ReflectionTestUtils.setField(account, "id", id);
        return account;
    }

    private BankTransaction transaction(BankAccount account, TransactionKind kind, String amount, LocalDateTime made) {
        LocalDate day = made.toLocalDate();
        BankTransaction transaction = new BankTransaction(new StatementImport(account, Instant.EPOCH, day, day, 1), "fingerprint");
        transaction.setId(++lastId);
        transaction.setKind(kind);
        transaction.setAmount(new BigDecimal(amount));
        transaction.setFee(BigDecimal.ZERO);
        transaction.setStartedAt(made);
        transaction.setCompletedAt(made);
        return transaction;
    }

    private BankTransaction received(BankAccount account, String amount) {
        BankTransaction money = transaction(account, TransactionKind.TRANSFER, amount, RECEIVED);
        money.setPartnerName("I*** F***");
        return money;
    }

    private BankTransaction paid(BankAccount account, String amount, LocalDateTime made) {
        BankTransaction payment = transaction(account, TransactionKind.CARD, amount, made);
        payment.setShop("Corner Grocery");
        return payment;
    }

    private Map<Long, List<BillPaymentDto>> suggestions(BankTransaction money, BankTransaction... payments) {
        return suggestions(List.of(money), List.of(payments));
    }

    private Map<Long, List<BillPaymentDto>> suggestions(List<BankTransaction> received, List<BankTransaction> payments) {
        lenient().when(transactions.findByIdsAndUser(anyCollection(), any())).thenReturn(received);
        lenient().when(transactions.findPayments(any(), any(), any())).thenReturn(payments);
        return service.suggestions(user, received.stream().map(this::dto).toList());
    }

    private TransactionDto dto(BankTransaction money) {
        return mapper.toDto(money, null, null, null, null, null);
    }

    /** People round a share up or down, to whole forints or to cents. */
    @ParameterizedTest
    @CsvSource({
            "HUF, 6000, -12000, true", "HUF, 4000, -12000, true", "HUF, 3000, -12000, true", "HUF, 2400, -12000, false", "HUF, 12000, -12000, false",
            "HUF, 3333, -10000, true", "HUF, 3334, -10000, true", "HUF, 3335, -10000, false", "HUF, 3332, -10000, false", "HUF, 4999, -10000, false",
            "HUF, 6000, -12001, true", "HUF, 6001, -12001, true",
            "EUR, 3.33, -10, true", "EUR, 3.34, -10, true", "EUR, 3.35, -10, false", "EUR, 3, -10, false", "EUR, 5.01, -10, false"
    })
    void testSuggestsAnEqualShare(String currency, String money, String cost, boolean suggested) {
        BankAccount account = account(1, Bank.REVOLUT, currency);

        assertEquals(suggested, !suggestions(received(account, money), paid(account, cost, RECEIVED.minusDays(2))).isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"2026-12-02T00:00, true", "2026-12-01T23:59, false", "2026-12-09T12:00, true", "2026-12-09T12:01, false"})
    void testSuggestsPaymentsOfTheSevenDaysBefore(LocalDateTime made, boolean suggested) {
        assertEquals(suggested, !suggestions(received(everyday, "6000"), paid(everyday, "-12000", made)).isEmpty());
    }

    @Test
    void testADayWithoutATimeIsNotBeforeThePaymentsOfThatDay() {
        BankTransaction money = received(everyday, "6000");
        money.setStartedAt(RECEIVED.toLocalDate().atStartOfDay());

        assertEquals(1, suggestions(money, paid(everyday, "-12000", RECEIVED)).size());
    }

    @Test
    void testSuggestsTheNearestFirstAndOnlyWhatIsNotPaidBackYet() {
        BankTransaction far = paid(everyday, "-12000", RECEIVED.minusDays(5));
        BankTransaction near = paid(everyday, "-18000", RECEIVED.minusDays(1));
        BankTransaction paidBack = paid(everyday, "-12000", RECEIVED.minusDays(2));
        BankTransaction before = received(everyday, "6001");
        before.setPaidBackFor(paidBack);
        when(transactions.findPaidBack(user)).thenReturn(List.of(before));
        BankTransaction money = received(everyday, "6000");

        assertEquals(List.of(near.getId(), far.getId()),
                suggestions(money, far, near, paidBack).get(money.getId()).stream().map(BillPaymentDto::transactionId).toList());
    }

    @Test
    void testSuggestsNothingForCompaniesOwnTransfersAndOtherAccounts() {
        BankTransaction salary = received(everyday, "6000");
        salary.setPartnerName("Invented Firm Ltd.");
        assertEquals(Map.of(), suggestions(salary, paid(everyday, "-12000", RECEIVED)));

        BankAccount otp = account(2, Bank.OTP, "HUF");
        BankTransaction topUp = paid(otp, "-12000", RECEIVED);
        topUp.setShop("Revolut**1234*");
        BankTransaction own = paid(otp, "-12000", RECEIVED);
        own.setCategory(new Category(StandardCategory.OWN_TRANSFER));
        BankTransaction sent = transaction(otp, TransactionKind.TRANSFER, "-12000", RECEIVED);
        assertEquals(Map.of(), suggestions(received(otp, "6000"), topUp, own, sent, paid(everyday, "-12000", RECEIVED)));
    }

    @Test
    void testAsksNothingWhenTheUserHasSaidWhatEverythingIs() {
        BankTransaction known = received(everyday, "6000");
        known.setExcluded(true);

        assertEquals(Map.of(), service.suggestions(user, List.of(dto(known), dto(paid(everyday, "-12000", RECEIVED)))));
        verifyNoInteractions(transactions);
    }

    /** People who split bills send money for other things too, but an own transfer stays one. */
    @ParameterizedTest
    @CsvSource({"OTHER_INCOME, OTHER_INCOME, true", "OTHER_INCOME, GROCERIES, false", "OTHER_INCOME, , false", "OWN_TRANSFER, OWN_TRANSFER, false"})
    void testTheCategoryRememberedForThePartnerDoesNotEndASuggestion(StandardCategory own, StandardCategory remembered, boolean suggested) {
        BankTransaction money = received(everyday, "6000");
        money.setPartnerHash("hash");
        money.setCategory(category(own));
        if (remembered != null) {
            when(categoryRules.rules(user)).thenReturn(Map.of(CategoryKey.of(money), new CategoryChoice(category(remembered), null)));
        }

        assertEquals(suggested, !suggestions(money, paid(everyday, "-12000", RECEIVED)).isEmpty());
    }

    private static Category category(StandardCategory standard) {
        Category category = new Category(standard);
        category.setId(100L + standard.ordinal());
        return category;
    }

    @Test
    void testAsksOnceForAPage() {
        List<BankTransaction> received = IntStream.range(0, 100).mapToObj(i -> received(everyday, "6000")).toList();

        assertEquals(100, suggestions(received, List.of(paid(everyday, "-12000", RECEIVED))).size());

        verify(transactions, times(1)).findPayments(List.of(everyday), LocalDate.of(2026, 12, 2).atStartOfDay(), LocalDate.of(2026, 12, 10).atStartOfDay());
        verify(transactions, times(1)).findPaidBack(user);
    }

    @Test
    void testLinkingTakesOverWhetherThePaymentIsExcluded() {
        BankTransaction money = received(everyday, "5000");
        BankTransaction payment = paid(everyday, "-12000", RECEIVED.minusDays(30));
        payment.setExcluded(true);
        List.of(money, payment).forEach(one -> when(transactions.findByIdAndUser(one.getId(), user)).thenReturn(Optional.of(one)));

        service.link(user, money.getId(), payment.getId());

        assertSame(payment, money.getPaidBackFor());
        assertTrue(money.isExcluded());
        assertNull(money.getCategory());
        verify(users).lock(1L);

        service.undo(user, money.getId());
        assertNull(money.getPaidBackFor());
        assertFalse(money.isExcluded());
        verify(ownTransfers).recognise(user);
    }
}
