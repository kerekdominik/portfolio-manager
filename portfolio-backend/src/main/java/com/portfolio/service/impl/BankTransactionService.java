package com.portfolio.service.impl;

import com.portfolio.dto.statement.BankAccountDto;
import com.portfolio.dto.statement.TransactionPageDto;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.User;
import com.portfolio.exception.NotFoundException;
import com.portfolio.mapper.BankMapper;
import com.portfolio.repository.BankAccountRepository;
import com.portfolio.repository.BankTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;

import java.util.List;

/** The saved transactions of a user and the bank accounts they are on. */
@Service
@RequiredArgsConstructor
public class BankTransactionService {

    private static final int PAGE_SIZE = 100;

    private final BankAccountRepository accounts;
    private final BankTransactionRepository transactions;
    private final BankMapper mapper;

    public List<BankAccountDto> accounts(User user) {
        return accounts.findByUserOrderById(user).stream().map(mapper::toDto).toList();
    }

    /** @param accountId null for all accounts */
    public TransactionPageDto transactions(User user, Long accountId, int page) {
        List<BankAccount> chosen = accountId == null ? accounts.findByUserOrderById(user)
                : List.of(accounts.findByIdAndUser(accountId, user)
                        .orElseThrow(() -> new NotFoundException("Bank account not found")));
        Slice<BankTransaction> found = transactions.findByAccountInOrderByCompletedAtDescIdDesc(
                chosen, PageRequest.of(page, PAGE_SIZE));
        return new TransactionPageDto(found.map(mapper::toDto).getContent(), found.hasNext());
    }
}
