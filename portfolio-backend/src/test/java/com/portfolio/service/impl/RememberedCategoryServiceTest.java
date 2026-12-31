package com.portfolio.service.impl;

import com.portfolio.dto.category.RememberedCategoryDto;
import com.portfolio.dto.category.RememberedChangeDto;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.CategoryRule;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.CategoryType;
import com.portfolio.entity.enums.InvestmentAccount;
import com.portfolio.entity.enums.RememberedBy;
import com.portfolio.exception.NotFoundException;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.CategoryRuleRepository;
import com.portfolio.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RememberedCategoryServiceTest {

    private static final CategoryKey BROKER = new CategoryKey(RememberedBy.PARTNER_SENT, "hash");

    @Mock
    private UserRepository users;
    @Mock
    private CategoryService categories;
    @Mock
    private CategoryRuleService ruleService;
    @Mock
    private CategoryRuleRepository rules;
    @Mock
    private BankTransactionRepository transactions;

    @InjectMocks
    private RememberedCategoryService service;

    private final User user = User.builder().id(1L).build();
    private final Category investing = new Category(null, "Investing", CategoryType.INVESTING, false);

    @Test
    void testListsWhatHasNoTransactionAnyMoreWithoutShowingTheHash() {
        when(rules.findByUser(user)).thenReturn(List.of(new CategoryRule(user, RememberedBy.PARTNER_SENT, "hash", null)));
        when(transactions.findByUserNewestFirst(user)).thenReturn(List.of());

        RememberedCategoryDto remembered = service.list(user).get(0);

        assertTrue(remembered.decideEachTime());
        assertNull(remembered.shop());
        assertNull(remembered.lastDay());
        assertEquals(0, remembered.transactions());
    }

    @Test
    void testChangingWhereAnInvestmentWentKeepsWhatWasSaidDifferently() {
        ReflectionTestUtils.setField(investing, "id", 3L);
        BankTransaction ibkr = invested(InvestmentAccount.IBKR);
        BankTransaction notAsked = invested(null);
        BankTransaction manual = invested(InvestmentAccount.MANUAL);
        CategoryChoice choice = new CategoryChoice(investing, InvestmentAccount.MANUAL);
        when(rules.findByIdAndUser(5L, user)).thenReturn(Optional.of(new CategoryRule(user, RememberedBy.PARTNER_SENT, "hash", investing)));
        when(ruleService.rules(user)).thenReturn(Map.of(BROKER, new CategoryChoice(investing, InvestmentAccount.IBKR)));
        when(categories.choice(user, 3L, InvestmentAccount.MANUAL)).thenReturn(choice);
        when(ruleService.same(user, BROKER)).thenReturn(List.of(ibkr, notAsked, manual));

        service.change(user, 5, new RememberedChangeDto(3L, InvestmentAccount.MANUAL, null));

        verify(ruleService).save(user, BROKER, choice);
        assertEquals(InvestmentAccount.MANUAL, ibkr.getInvestedIn());
        assertEquals(InvestmentAccount.MANUAL, notAsked.getInvestedIn());
    }

    private BankTransaction invested(InvestmentAccount account) {
        BankTransaction transaction = new BankTransaction();
        transaction.setCategory(investing);
        transaction.setInvestedIn(account);
        return transaction;
    }

    @Test
    void testForgettingSomethingUnknownIsNotFound() {
        when(rules.findByIdAndUser(5L, user)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> service.forget(user, 5));
    }
}
