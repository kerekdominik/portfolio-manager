package com.portfolio.service.impl;

import com.portfolio.dto.statement.TransactionDto;
import com.portfolio.entity.BankTransaction;

/** @param dto what a list shows of the transaction */
record ListedTransaction(BankTransaction transaction, TransactionDto dto) {
}
