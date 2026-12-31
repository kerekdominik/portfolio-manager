package com.portfolio.service.impl;

import com.portfolio.dto.statement.TransactionDto;
import com.portfolio.dto.statement.TransactionDto.Contribution;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.User;
import com.portfolio.exception.InvalidStatementException;
import com.portfolio.exception.NotFoundException;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContributionServiceTest {

    @Mock
    private UserRepository users;
    @Mock
    private BankTransactionRepository transactions;
    @Mock
    private BankTransactionService listing;
    @Mock
    private TransactionDto dto;
    @InjectMocks
    private ContributionService service;

    private final User user = User.builder().id(1).build();
    private final BankTransaction transaction = new BankTransaction();

    @BeforeEach
    void setUp() {
        transaction.setId(7L);
    }

    private void found(Contribution contribution) {
        when(transactions.findByIdAndUser(7L, user)).thenReturn(Optional.of(transaction));
        when(listing.listed(user, List.of(transaction))).thenReturn(List.of(new ListedTransaction(transaction, dto)));
        when(dto.contribution()).thenReturn(contribution);
    }

    @Test
    void testMarksAPaymentAndTakesItBack() {
        found(Contribution.BY_OTHERS);

        assertSame(dto, service.mark(user, 7L, true));
        assertTrue(transaction.isPaidByUser());
        verify(users).lock(1L);

        service.mark(user, 7L, false);
        assertFalse(transaction.isPaidByUser());
    }

    @Test
    void testRefusesWhatIsNoPaymentIntoAJointAccount() {
        found(null);

        assertThrows(InvalidStatementException.class, () -> service.mark(user, 7L, true));
        assertFalse(transaction.isPaidByUser());
    }

    @Test
    void testDoesNotFindTheTransactionOfSomeoneElse() {
        when(transactions.findByIdAndUser(7L, user)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> service.mark(user, 7L, true));
    }
}
