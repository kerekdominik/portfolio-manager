package com.portfolio.service.impl;

import com.portfolio.dto.statement.TransactionDto;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.User;
import com.portfolio.exception.NotFoundException;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Stream;

/** Keeps single transactions out of the figures of the cash flow. */
@Service
@RequiredArgsConstructor
public class ExclusionService {

    private final UserRepository users;
    private final BankTransactionRepository transactions;
    private final BankTransactionService listing;

    /** @return what a list shows of the transaction now */
    @Transactional
    public TransactionDto exclude(User user, long transactionId, boolean excluded) {
        users.lock(user.getId());
        BankTransaction transaction = transactions.findByIdAndUser(transactionId, user)
                .orElseThrow(() -> new NotFoundException("Transaction not found"));
        billOf(transaction).filter(one -> one.isExcluded() != excluded).forEach(one -> change(one, excluded));
        return listing.listed(user, List.of(transaction)).get(0).dto();
    }

    /** With the payment it was paid back for and everything else that was, because a part of a bill would be a wrong figure. */
    private Stream<BankTransaction> billOf(BankTransaction transaction) {
        BankTransaction payment = transaction.getPaidBackFor() == null ? transaction : transaction.getPaidBackFor();
        return Stream.concat(Stream.of(payment), transactions.findByPaidBackFor(payment).stream());
    }

    /** A move to or from a pocket is listed once, but its fee can be on the row of the pocket. Of identical moves, one row goes along each time. */
    private void change(BankTransaction transaction, boolean excluded) {
        transaction.setExcluded(excluded);
        if (!transaction.isInPockets()) {
            transactions.findOtherSides(transaction).stream().filter(other -> other.isExcluded() != excluded)
                    .findFirst().ifPresent(other -> other.setExcluded(excluded));
        }
    }
}
