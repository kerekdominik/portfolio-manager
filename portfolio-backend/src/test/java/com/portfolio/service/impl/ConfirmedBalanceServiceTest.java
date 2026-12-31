package com.portfolio.service.impl;

import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.ConfirmedBalance;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.enums.TransactionKind;
import com.portfolio.exception.InvalidStatementException;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.ConfirmedBalanceRepository;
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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConfirmedBalanceServiceTest {

    private static final LocalDate TENTH = LocalDate.of(2026, 12, 10);

    @Mock
    private ConfirmedBalanceRepository confirmedBalanceRepository;
    @Mock
    private BankTransactionRepository transactions;
    @InjectMocks
    private ConfirmedBalanceService service;

    private final BankAccount account = new BankAccount();

    private static StatementRow unsaved(LocalDate day, String amount, String fee) {
        return new StatementRow(TransactionKind.CARD, StatementRow.CURRENT, day.atStartOfDay(), day.atStartOfDay(), "Shop",
                new BigDecimal(amount), new BigDecimal(fee), "HUF", true, null, "1", "Shop", null);
    }

    @Test
    void testExpectsTheConfirmedBalanceWithSavedAndNewRows() {
        StatementImport first = new StatementImport(account, Instant.EPOCH, TENTH, TENTH, 1);
        ReflectionTestUtils.setField(first, "id", 1L);
        BankTransaction saved = new BankTransaction(first, "fingerprint");
        saved.setCompletedAt(TENTH.plusDays(1).atStartOfDay());
        saved.setAmount(new BigDecimal("-100"));
        saved.setFee(new BigDecimal("5"));
        when(confirmedBalanceRepository.findByAccount(account))
                .thenReturn(List.of(new ConfirmedBalance(first, TENTH, true, new BigDecimal("1000"))));
        when(transactions.findByAccount(account)).thenReturn(List.of(saved));

        BigDecimal expected = service.expected(account, TENTH.plusDays(5), List.of(unsaved(TENTH.plusDays(2), "-200", "1")));

        assertEquals(new BigDecimal("694"), expected);
        assertEquals(new BigDecimal("895"), service.of(account).last());
    }

    @Test
    void testExpectsNothingBeforeTheFirstBalance() {
        assertNull(service.expected(account, TENTH, List.of()));
    }

    @Test
    void testValidatesTheBalance() {
        assertDoesNotThrow(() -> ConfirmedBalanceService.validate(new BigDecimal("-1234567890123.450")));
        for (BigDecimal wrong : List.of(new BigDecimal("12345678901234"), new BigDecimal("0.001"), new BigDecimal("1E+2147483647"))) {
            assertThrows(InvalidStatementException.class, () -> ConfirmedBalanceService.validate(wrong));
        }
        assertThrows(InvalidStatementException.class, () -> ConfirmedBalanceService.validate(null));
    }
}
