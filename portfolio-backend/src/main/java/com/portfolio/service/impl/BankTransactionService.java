package com.portfolio.service.impl;

import com.portfolio.dto.statement.BankAccountDto;
import com.portfolio.dto.statement.StatementImportDto;
import com.portfolio.dto.statement.TransactionPageDto;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import com.portfolio.exception.NotFoundException;
import com.portfolio.mapper.BankMapper;
import com.portfolio.repository.BankAccountRepository;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.StatementImportRepository;
import com.portfolio.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** The saved transactions of a user, the bank accounts they are on and the imports they came with. */
@Service
@RequiredArgsConstructor
public class BankTransactionService {

    private static final int PAGE_SIZE = 100;

    private final UserRepository users;
    private final BankAccountRepository accounts;
    private final StatementImportRepository imports;
    private final BankTransactionRepository transactions;
    private final BankMapper mapper;

    public List<BankAccountDto> accounts(User user) {
        return accounts.findByUserOrderById(user).stream().map(mapper::toDto).toList();
    }

    /** @param accountId null for all accounts */
    public TransactionPageDto transactions(User user, Long accountId, int page) {
        List<BankAccount> chosen = accountId == null ? accounts.findByUserOrderById(user)
                : List.of(account(user, accountId));
        Slice<BankTransaction> found = transactions.findByAccountInOrderByCompletedAtDescIdDesc(
                chosen, PageRequest.of(page, PAGE_SIZE));
        return new TransactionPageDto(found.map(mapper::toDto).getContent(), found.hasNext());
    }

    public List<StatementImportDto> imports(User user) {
        return imports.findByUser(user).stream().map(mapper::toDto).toList();
    }

    /** Removes exactly the transactions the import added. */
    @Transactional
    public void undoImport(User user, long importId) {
        waitForUploads(user);
        StatementImport statementImport = imports.findByIdAndUser(importId, user)
                .orElseThrow(() -> new NotFoundException("Import not found"));
        transactions.deleteByImport(statementImport);
        imports.delete(statementImport);
    }

    @Transactional
    public void deleteAccount(User user, long accountId) {
        waitForUploads(user);
        BankAccount account = account(user, accountId);
        transactions.deleteByAccount(account);
        imports.deleteByAccount(account);
        accounts.delete(account);
    }

    /** Otherwise an upload could be adding rows to what is being deleted. */
    private void waitForUploads(User user) {
        users.lock(user.getId());
    }

    private BankAccount account(User user, long accountId) {
        return accounts.findByIdAndUser(accountId, user)
                .orElseThrow(() -> new NotFoundException("Bank account not found"));
    }
}
