package com.portfolio.service.impl;

import com.portfolio.dto.category.SortOutDto;
import com.portfolio.dto.category.SortedOutDto;
import com.portfolio.dto.category.SortedOutDto.RememberedBeforeDto;
import com.portfolio.dto.category.UncategorisedDto;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.CategoryType;
import com.portfolio.entity.enums.InvestmentAccount;
import com.portfolio.entity.enums.RememberedBy;
import com.portfolio.entity.enums.TransactionKind;
import com.portfolio.exception.InvalidStatementException;
import com.portfolio.mapper.BankMapper;
import com.portfolio.repository.BankAccountRepository;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SortOutServiceTest {

    private static final CategoryKey CAFE = new CategoryKey(RememberedBy.SHOP, "Bean Cafe");

    @Mock
    private UserRepository users;
    @Mock
    private BankAccountRepository accounts;
    @Mock
    private BankTransactionRepository transactions;
    @Mock
    private CategoryService categories;
    @Mock
    private CategoryRuleService rules;
    @Mock
    private ExchangeRateService exchangeRates;
    @Mock
    private CategorySuggestionService suggestions;
    @Spy
    private BankMapper mapper = Mappers.getMapper(BankMapper.class);

    @InjectMocks
    private SortOutService service;

    private final User user = User.builder().id(1L).build();
    private final BankAccount account = new BankAccount();
    private final Category eatingOut = new Category(null, "Eating out", CategoryType.SPENDING, false);

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(account, "id", 4L);
        ReflectionTestUtils.setField(eatingOut, "id", 3L);
        account.setCurrency("EUR");
        lenient().when(accounts.findByUserOrderById(user)).thenReturn(List.of(account));
        lenient().when(categories.choice(user, 3L, null)).thenReturn(new CategoryChoice(eatingOut, null));
    }

    private BankTransaction card(long id, String shop) {
        BankTransaction transaction = new BankTransaction(
                new StatementImport(account, Instant.EPOCH, LocalDate.EPOCH, LocalDate.EPOCH, 1), "fingerprint" + id);
        ReflectionTestUtils.setField(transaction, "id", id);
        transaction.setKind(TransactionKind.CARD);
        transaction.setShop(shop);
        transaction.setAmount(BigDecimal.valueOf(-5));
        transaction.setCompletedAt(LocalDate.of(2026, 12, 1).atStartOfDay());
        return transaction;
    }

    private void givenWithoutCategory(BankTransaction... found) {
        when(transactions.findWithoutCategory(any(), any(), any())).thenReturn(List.of(found));
    }

    @Test
    void testCountsWhatIsInNoLineAndLeavesOutATotalWithoutARate() {
        givenWithoutCategory(card(9, "Bean Cafe"), card(8, null), card(7, "Everything Shop"));
        when(rules.rules(user)).thenReturn(Map.of(new CategoryKey(RememberedBy.SHOP, "Everything Shop"), CategoryChoice.NONE));
        when(exchangeRates.between(any(), any(), any())).thenReturn((from, to, day) -> Optional.empty());

        UncategorisedDto found = service.uncategorised(user, null, null, null);

        assertEquals(1, found.lines().size());
        assertEquals("Bean Cafe", found.lines().get(0).shop());
        assertNull(found.lines().get(0).converted());
        assertEquals(2, found.others());
    }

    @Test
    void testChoosesForTheWholeLineAndSaysWhatWasThereBefore() {
        BankTransaction newest = card(9, "Bean Cafe");
        BankTransaction older = card(8, "Bean Cafe");
        BankTransaction other = card(7, "Tea House");
        givenWithoutCategory(newest, older, other);
        when(rules.rules(user)).thenReturn(Map.of());

        SortedOutDto before = service.choose(user, new SortOutDto(List.of(9L), 3L, null, null, null, null));

        verify(rules).save(user, CAFE, new CategoryChoice(eatingOut, null));
        assertSame(eatingOut, older.getCategory());
        assertNull(other.getCategory());
        assertEquals(List.of(9L, 8L), before.transactionIds());
        assertEquals(List.of(new RememberedBeforeDto(9L, null, null, false)), before.remembered());
    }

    @Test
    void testRefusesALineForATransactionThatNamesNoShop() {
        givenWithoutCategory(card(8, null));
        SortOutDto choice = new SortOutDto(List.of(8L), 3L, null, null, null, null);

        assertThrows(InvalidStatementException.class, () -> service.choose(user, choice));
        verify(rules, never()).save(any(), any(), any());
    }

    @Test
    void testUndoLeavesOutWhatIsDeleted() {
        when(transactions.findByIdsAndUser(Set.of(9L), user)).thenReturn(List.of());

        service.undo(user, new SortedOutDto(List.of(9L), List.of(new RememberedBeforeDto(9L, null, null, null))));

        verify(rules, never()).forget(any(), any());
    }

    @Test
    void testUndoRemembersWhereMoneyWentOnlyForAnInvestment() {
        when(transactions.findByIdsAndUser(Set.of(9L), user)).thenReturn(List.of(card(9, "Bean Cafe")));
        when(categories.find(user, 3L)).thenReturn(Optional.of(eatingOut));

        service.undo(user, new SortedOutDto(List.of(), List.of(new RememberedBeforeDto(9L, 3L, InvestmentAccount.IBKR, false))));

        verify(rules).save(user, CAFE, new CategoryChoice(eatingOut, null));
    }

    @Test
    void testUndoBringsBackDecidingEachTime() {
        when(transactions.findByIdsAndUser(Set.of(9L), user)).thenReturn(List.of(card(9, "Bean Cafe")));

        service.undo(user, new SortedOutDto(List.of(), List.of(new RememberedBeforeDto(9L, null, null, true))));

        verify(rules).save(user, CAFE, CategoryChoice.NONE);
    }
}
