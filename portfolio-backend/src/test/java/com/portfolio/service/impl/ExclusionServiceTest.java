package com.portfolio.service.impl;

import com.portfolio.dto.statement.TransactionDto;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.User;
import com.portfolio.exception.NotFoundException;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExclusionServiceTest {

    @Mock
    private UserRepository users;
    @Mock
    private BankTransactionRepository transactions;
    @Mock
    private BankTransactionService listing;
    @Mock
    private TransactionDto dto;
    @InjectMocks
    private ExclusionService service;

    private final User user = User.builder().id(1).build();
    private final BankTransaction transaction = new BankTransaction();

    private void found() {
        when(transactions.findByIdAndUser(7L, user)).thenReturn(Optional.of(transaction));
        when(listing.listed(user, List.of(transaction))).thenReturn(List.of(new ListedTransaction(transaction, dto)));
    }

    @Test
    void testExcludesATransactionAndIncludesItAgain() {
        found();

        assertSame(dto, service.exclude(user, 7L, true));
        assertTrue(transaction.isExcluded());
        verify(users).lock(1L);

        service.exclude(user, 7L, false);
        assertFalse(transaction.isExcluded());
    }

    @Test
    void testASplitBillIsExcludedFromEitherOfItsTransactions() {
        BankTransaction payment = new BankTransaction();
        BankTransaction other = new BankTransaction();
        transaction.setPaidBackFor(payment);
        found();
        when(transactions.findByPaidBackFor(payment)).thenReturn(List.of(transaction, other));

        service.exclude(user, 7L, true);

        assertEquals(List.of(true, true, true), List.of(payment.isExcluded(), transaction.isExcluded(), other.isExcluded()));
    }

    @Test
    void testOneRowInThePocketsGoesAlongWithEachOfTwoIdenticalMoves() {
        found();
        List<BankTransaction> inPockets = List.of(new BankTransaction(), new BankTransaction());
        when(transactions.findOtherSides(transaction)).thenReturn(inPockets);

        service.exclude(user, 7L, true);
        service.exclude(user, 7L, true);
        assertEquals(List.of(true, false), inPockets.stream().map(BankTransaction::isExcluded).toList());

        service.exclude(user, 7L, false);
        assertEquals(List.of(false, false), inPockets.stream().map(BankTransaction::isExcluded).toList());
    }

    @Test
    void testEachSideOfAMoveBetweenPocketsIsListedByItself() {
        found();
        transaction.setInPockets(true);

        service.exclude(user, 7L, true);

        verify(transactions, never()).findOtherSides(transaction);
    }

    @Test
    void testDoesNotFindTheTransactionOfSomeoneElse() {
        when(transactions.findByIdAndUser(7L, user)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> service.exclude(user, 7L, true));
    }
}
