package com.portfolio.service.impl;

import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.CategoryRule;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.RememberedBy;
import com.portfolio.entity.enums.StandardCategory;
import com.portfolio.entity.enums.TransactionKind;
import com.portfolio.exception.InvalidStatementException;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.CategoryRuleRepository;
import com.portfolio.repository.TransferPairRepository;
import com.portfolio.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CategoryRuleServiceTest {

    @Mock
    private UserRepository users;
    @Mock
    private CategoryService categories;
    @Mock
    private CategoryRuleRepository rules;
    @Mock
    private BankTransactionRepository transactions;
    @Mock
    private TransferPairRepository pairs;
    @InjectMocks
    private CategoryRuleService service;

    private final User user = User.builder().id(1).build();
    private final Category other = new Category(StandardCategory.OTHER);
    private final Category housing = new Category(StandardCategory.HOUSING);

    private static BankTransaction transfer(long id, String partnerHash) {
        StatementImport statementImport = new StatementImport(new BankAccount(), Instant.EPOCH, LocalDate.EPOCH, LocalDate.EPOCH, 1);
        BankTransaction transaction = new BankTransaction(statementImport, "fingerprint" + id);
        ReflectionTestUtils.setField(transaction, "id", id);
        transaction.setKind(TransactionKind.TRANSFER);
        transaction.setPartnerHash(partnerHash);
        transaction.setAmount(BigDecimal.valueOf(-5));
        return transaction;
    }

    @Test
    void testChangesTheRuleAndAllMoneySentToThePartnerButNoMoves() {
        BankTransaction rent = transfer(7, "hash");
        BankTransaction before = transfer(8, "hash");
        BankTransaction move = transfer(9, "hash");
        BankTransaction received = transfer(10, "hash");
        received.setAmount(BigDecimal.TEN);
        CategoryRule rule = new CategoryRule(user, RememberedBy.PARTNER_SENT, "hash", other);
        when(transactions.findByIdAndUser(7L, user)).thenReturn(Optional.of(rent));
        when(categories.available(user, 3)).thenReturn(housing);
        when(transactions.findMoves(List.of(rent))).thenReturn(Set.of());
        when(rules.findByUserAndRememberedByAndRememberedValue(user, RememberedBy.PARTNER_SENT, "hash")).thenReturn(Optional.of(rule));
        when(transactions.findByPartner(user, "hash")).thenReturn(List.of(rent, before, move, received));
        when(transactions.findMoves(List.of(rent, before, move))).thenReturn(Set.of(9L));

        assertEquals(List.of(7L, 8L), service.correct(user, 7, 3, true, null));

        assertSame(housing, rule.getCategory());
        assertSame(housing, before.getCategory());
        assertNull(move.getCategory());
        assertNull(received.getCategory());
    }

    @Test
    void testRemembersNothingWithoutAPartner() {
        BankTransaction unknown = transfer(7, null);
        when(transactions.findByIdAndUser(7L, user)).thenReturn(Optional.of(unknown));
        when(categories.available(user, 3)).thenReturn(housing);
        when(transactions.findMoves(List.of(unknown))).thenReturn(Set.of());

        assertEquals(List.of(7L), service.correct(user, 7, 3, true, null));

        assertSame(housing, unknown.getCategory());
        verify(rules, never()).save(any());
    }

    @Test
    void testRefusesAMove() {
        BankTransaction move = transfer(7, "hash");
        when(transactions.findByIdAndUser(7L, user)).thenReturn(Optional.of(move));
        when(transactions.findMoves(List.of(move))).thenReturn(Set.of(7L));

        assertThrows(InvalidStatementException.class, () -> service.correct(user, 7, 3, false, null));
    }
}
