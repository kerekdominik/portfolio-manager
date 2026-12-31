package com.portfolio.service.impl;

import com.portfolio.dto.statement.TransferPairDto;
import com.portfolio.dto.statement.TransferPairDto.PairType;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.TransferPair;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.Bank;
import com.portfolio.entity.enums.StandardCategory;
import com.portfolio.entity.enums.TransactionKind;
import com.portfolio.exception.NotFoundException;
import com.portfolio.mapper.BankMapper;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.CategoryRepository;
import com.portfolio.repository.TransferPairRepository;
import com.portfolio.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OwnTransferServiceTest {

    @Mock
    private UserRepository users;
    @Mock
    private BankTransactionRepository transactions;
    @Mock
    private TransferPairRepository pairs;
    @Mock
    private CategoryRepository categories;
    @Mock
    private BankMapper mapper;
    @InjectMocks
    private OwnTransferService service;
    @Captor
    private ArgumentCaptor<List<TransferPair>> saved;

    private final User user = User.builder().id(1).build();
    private final Category ownTransfer = new Category(StandardCategory.OWN_TRANSFER);
    private final BankTransaction outgoing = transfer(1, "-500");
    private final BankTransaction incoming = transfer(2, "500");

    /** Each on an account of its own. */
    private BankTransaction transfer(long id, String amount) {
        BankAccount account = new BankAccount(user, Bank.REVOLUT, "HUF", "Account " + id, false);
        ReflectionTestUtils.setField(account, "id", id);
        LocalDate day = LocalDate.of(2026, 12, 1);
        BankTransaction transaction = new BankTransaction(new StatementImport(account, Instant.EPOCH, day, day, 1), "fingerprint" + id);
        ReflectionTestUtils.setField(transaction, "id", id);
        transaction.setKind(TransactionKind.TRANSFER);
        transaction.setStartedAt(day.atStartOfDay());
        transaction.setAmount(new BigDecimal(amount));
        return transaction;
    }

    @BeforeEach
    void setUp() {
        lenient().when(categories.findByStandard(StandardCategory.OWN_TRANSFER)).thenReturn(Optional.of(ownTransfer));
        lenient().when(transactions.findPairable(user)).thenReturn(List.of(incoming, outgoing));
    }

    @Test
    void testSavesPairsAndGivesTheRestTheirCategory() {
        service.recognise(user);

        verify(users).lock(1L);
        verify(pairs).saveAll(saved.capture());
        assertEquals(1, saved.getValue().size());
        assertSame(outgoing, saved.getValue().get(0).getOutgoing());
        assertSame(incoming, saved.getValue().get(0).getIncoming());
        assertFalse(saved.getValue().get(0).isUndone());
        verify(transactions).categoriseOwnTransfers(user, ownTransfer);
    }

    @Test
    void testDoesNotPairAgainWhatWasUndone() {
        TransferPair pair = new TransferPair(outgoing, incoming, false);
        when(transactions.findByIdAndUser(2L, user)).thenReturn(Optional.of(incoming));
        when(pairs.findPairsOf(List.of(incoming))).thenReturn(List.of(pair));
        when(pairs.findByUserAndUndone(user, true)).thenReturn(List.of(pair));
        when(pairs.findByUserAndUndone(user, false)).thenReturn(List.of());

        service.undo(user, 2);

        assertTrue(pair.isUndone());
        verify(pairs).saveAll(List.of());
    }

    @Test
    void testRefusesToUndoWhatIsNotPaired() {
        when(transactions.findByIdAndUser(2L, user)).thenReturn(Optional.of(incoming));

        assertThrows(NotFoundException.class, () -> service.undo(user, 2));
    }

    @Test
    void testFindsWhatAllPairedTransactionsOfTheUserAre() {
        incoming.getAccount().setJoint(true);
        when(pairs.findByUserAndUndone(user, false)).thenReturn(List.of(new TransferPair(outgoing, incoming, false)));
        TransferPairDto toJoint = new TransferPairDto(PairType.JOINT_ACCOUNT, "Account 2", LocalDate.of(2026, 12, 1), 2L, null);
        TransferPairDto fromPersonal = new TransferPairDto(PairType.CONTRIBUTION, "Account 1", LocalDate.of(2026, 12, 1), 1L, null);
        when(mapper.toDto(incoming, PairType.JOINT_ACCOUNT)).thenReturn(toJoint);
        when(mapper.toDto(outgoing, PairType.CONTRIBUTION)).thenReturn(fromPersonal);

        assertEquals(Map.of(1L, toJoint, 2L, fromPersonal), service.pairsOf(user));
    }
}
