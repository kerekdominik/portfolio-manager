package com.portfolio.service.impl;

import com.portfolio.dto.statement.TransactionDto;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.User;
import com.portfolio.exception.InvalidStatementException;
import com.portfolio.exception.NotFoundException;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** What the user says about money paid into a joint account. */
@Service
@RequiredArgsConstructor
public class ContributionService {

    private final UserRepository users;
    private final BankTransactionRepository transactions;
    private final BankTransactionService listing;

    /**
     * A pair found later says whose it was, whatever is marked here.
     *
     * @param byUser false if someone else paid it, which also takes the category away that would count instead
     * @return what a list shows of the transaction now
     */
    @Transactional
    public TransactionDto mark(User user, long transactionId, boolean byUser) {
        users.lock(user.getId());
        BankTransaction transaction = transactions.findByIdAndUser(transactionId, user)
                .orElseThrow(() -> new NotFoundException("Transaction not found"));
        if (listed(user, transaction).contribution() == null) {
            throw new InvalidStatementException("Only a payment into a joint account without another side can be marked");
        }
        transaction.setPaidByUser(byUser);
        if (!byUser) {
            CategoryRuleService.give(transaction, CategoryChoice.NONE);
        }
        return listed(user, transaction);
    }

    private TransactionDto listed(User user, BankTransaction transaction) {
        return listing.listed(user, List.of(transaction)).get(0).dto();
    }
}
