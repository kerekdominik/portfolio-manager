package com.portfolio.service.impl;

import com.portfolio.entity.User;
import com.portfolio.repository.BankAccountRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OwnTransfersAtStartTest {

    @Mock
    private BankAccountRepository accounts;
    @Mock
    private OwnTransferService ownTransfers;
    @InjectMocks
    private OwnTransfersAtStart atStart;

    @Test
    void testAFailureForOneUserDoesNotStopTheOthers() {
        User first = User.builder().id(1).build();
        User second = User.builder().id(2).build();
        when(accounts.findOwners()).thenReturn(List.of(first, second));
        doThrow(new IllegalStateException("expected in this test")).when(ownTransfers).recognise(first);

        atStart.run(null);

        verify(ownTransfers).recognise(second);
    }
}
