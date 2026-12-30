package com.portfolio.dto.statement;

import com.portfolio.entity.enums.TransactionKind;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * @param day  the day it was completed
 * @param shop null for anything but a card payment
 */
public record TransactionDto(Long id, LocalDate day, TransactionKind kind, String shop, BigDecimal amount, BigDecimal fee,
                             String currency, String accountName) {
}
