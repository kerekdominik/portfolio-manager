package com.portfolio.service.impl;

import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Pocket;
import com.portfolio.entity.User;
import com.portfolio.exception.InvalidStatementException;
import com.portfolio.exception.NotFoundException;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.PocketRepository;
import com.portfolio.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PocketServiceTest {

    @Mock
    private UserRepository users;
    @Mock
    private PocketRepository pockets;
    @Mock
    private BankTransactionRepository transactions;
    @InjectMocks
    private PocketService service;

    private final User user = new User();
    private final BankAccount account = new BankAccount();

    @BeforeEach
    void setUp() {
        user.setId(1L);
    }

    private BankTransaction row(boolean inPockets, Pocket pocket) {
        BankTransaction row = new BankTransaction();
        row.setAccount(account);
        row.setInPockets(inPockets);
        row.setPocket(pocket);
        return row;
    }

    private void found(BankTransaction row, BankTransaction... otherSides) {
        when(transactions.findByIdAndUser(7L, user)).thenReturn(Optional.of(row));
        when(transactions.findOtherSides(row)).thenReturn(List.of(otherSides));
    }

    @Test
    void testANewPocketIsNotShared() {
        Pocket pocket = new Pocket(account, "Holiday");

        assertEquals("Holiday", pocket.getName());
        assertFalse(pocket.isShared());
    }

    @Test
    void testOnlyOneSharedPocketGetsTheRowsOfOthers() {
        Pocket pocket = new Pocket(account, "Holiday");
        when(pockets.findByIdAndUser(5L, user)).thenReturn(Optional.of(pocket));
        when(pockets.findByAccountAndSharedTrue(account)).thenReturn(List.of(pocket));

        service.share(user, 5L, true);

        assertTrue(pocket.isShared());
        verify(users).lock(1L);
        verify(transactions).giveOthersRowsTo(pocket, account);
    }

    @Test
    void testRowsOfOthersHaveNoPocketWhenSeveralAreShared() {
        when(pockets.findByAccountAndSharedTrue(account))
                .thenReturn(List.of(new Pocket(account, "Holiday"), new Pocket(account, "Car")));

        service.giveOthersRowsToTheSharedPocket(account);

        verify(transactions).giveOthersRowsTo(null, account);
    }

    @Test
    void testNamingAMoveNamesItsOtherSideOnly() {
        Pocket holiday = new Pocket(account, "Holiday");
        Pocket car = new Pocket(account, "Car");
        BankTransaction row = row(false, holiday);
        BankTransaction ofAnother = row(true, car);
        BankTransaction itsOwn = row(true, holiday);
        found(row, ofAnother, itsOwn);
        when(pockets.findByAccountAndName(account, "Trip")).thenReturn(Optional.empty());
        when(pockets.save(any(Pocket.class))).thenAnswer(call -> call.getArgument(0));

        service.correct(user, 7L, "  Trip ", true);

        assertEquals("Trip", row.getPocket().getName());
        assertEquals("Trip", itsOwn.getPocket().getName());
        assertEquals("Car", ofAnother.getPocket().getName());
        assertFalse(row.isMadeByOther());
        assertTrue(row.isConfirmed());
        verify(pockets).deleteUnused(account);
    }

    @Test
    void testABlankNameClearsThePocket() {
        BankTransaction row = row(true, new Pocket(account, "Holiday"));
        found(row);

        service.correct(user, 7L, " ", true);

        assertNull(row.getPocket());
        assertTrue(row.isMadeByOther());
    }

    @Test
    void testRefusesWhatIsNotAPocketRow() {
        found(row(false, null));

        assertThrows(InvalidStatementException.class, () -> service.correct(user, 7L, "Holiday", false));
        assertThrows(NotFoundException.class, () -> service.correct(user, 8L, "Holiday", false));
        assertThrows(NotFoundException.class, () -> service.share(user, 5L, true));
    }
}
