package com.portfolio.service.impl;

import com.portfolio.dto.statement.TransactionDto;
import com.portfolio.dto.statement.TransferPairDto;
import com.portfolio.dto.statement.TransferPairDto.PairType;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.Bank;
import com.portfolio.entity.enums.StandardCategory;
import com.portfolio.mapper.BankMapper;
import com.portfolio.repository.BankAccountRepository;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.StatementImportRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BankTransactionServiceTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 1);

    @Mock
    private BankAccountRepository accounts;
    @Mock
    private StatementImportRepository imports;
    @Mock
    private BankTransactionRepository transactions;
    @Mock
    private OwnTransferService ownTransfers;
    @Mock
    private CategoryRuleService categoryRules;
    @Spy
    private BankMapper mapper = Mappers.getMapper(BankMapper.class);
    @InjectMocks
    private BankTransactionService service;

    private final User user = User.builder().id(1).build();

    private static BankTransaction transaction(BankAccount account, long id) {
        BankTransaction transaction = new BankTransaction(new StatementImport(account, Instant.EPOCH, DAY, DAY, 1), "fingerprint");
        transaction.setId(id);
        transaction.setAmount(BigDecimal.ONE);
        transaction.setStartedAt(DAY.atStartOfDay());
        transaction.setCompletedAt(DAY.atStartOfDay());
        return transaction;
    }

    @Test
    void theCategoryOfPairsIsLookedUpOnceForAList() {
        List<BankAccount> all = List.of(new BankAccount(user, Bank.REVOLUT, "HUF", "Everyday", false));
        Category ownTransfer = new Category(StandardCategory.OWN_TRANSFER);
        ownTransfer.setId(7L);
        when(accounts.findByUserOrderById(user)).thenReturn(all);
        when(transactions.findListed(all, false)).thenReturn(LongStream.range(0, 50).mapToObj(id -> transaction(all.get(0), id)).toList());
        when(ownTransfers.pairsOf(user)).thenReturn(LongStream.range(0, 50).boxed().collect(Collectors.toMap(Function.identity(),
                id -> new TransferPairDto(PairType.OWN_TRANSFER, "Second", DAY, 100 + id, null))));
        when(ownTransfers.categoryOf(PairType.OWN_TRANSFER)).thenReturn(ownTransfer);

        List<TransactionDto> listed = service.listed(user, null, false);

        assertEquals(50, listed.stream().filter(one -> one.categoryId() == 7L).count());
        verify(ownTransfers, times(1)).categoryOf(PairType.OWN_TRANSFER);
    }
}
