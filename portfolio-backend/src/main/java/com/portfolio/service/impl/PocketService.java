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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** What the user says about pockets. A statement names a pocket only when money is put into it. */
@Service
@RequiredArgsConstructor
public class PocketService {

    static final int LONGEST_NAME = 100;

    private final UserRepository users;
    private final PocketRepository pockets;
    private final BankTransactionRepository transactions;

    @Transactional
    public void share(User user, long pocketId, boolean shared) {
        users.lock(user.getId());
        Pocket pocket = pockets.findByIdAndUser(pocketId, user).orElseThrow(() -> new NotFoundException("Pocket not found"));
        pocket.setShared(shared);
        giveOthersRowsToTheSharedPocket(pocket.getAccount());
    }

    /**
     * @param name        null or blank if the pocket is not known
     * @param madeByOther ignored for a move, which has a row on the user's own side
     */
    @Transactional
    public void correct(User user, long transactionId, String name, boolean madeByOther) {
        users.lock(user.getId());
        BankTransaction transaction = transactions.findByIdAndUser(transactionId, user)
                .orElseThrow(() -> new NotFoundException("Transaction not found"));
        List<BankTransaction> otherSides = transactions.findOtherSides(transaction);
        if (!transaction.isInPockets() && otherSides.isEmpty()) {
            throw new InvalidStatementException("This transaction is not from a pocket");
        }
        BankAccount account = transaction.getAccount();
        String clean = name == null ? "" : clean(name);
        if (clean.length() > LONGEST_NAME) {
            throw new InvalidStatementException("Name is too long");
        }
        Pocket previous = transaction.getPocket();
        Pocket pocket = clean.isEmpty() ? null : named(account, clean);
        transaction.setPocket(pocket);
        transaction.setMadeByOther(madeByOther && otherSides.isEmpty());
        transaction.setConfirmed(true);
        // Between two pockets each side has its own. Of identical moves, the side with the same pocket belongs to this one.
        otherSides.stream().filter(other -> other.isInPockets() != transaction.isInPockets() && other.getPocket() == previous)
                .findFirst().ifPresent(other -> other.setPocket(pocket));
        pockets.deleteUnused(account);
    }

    Pocket named(BankAccount account, String name) {
        return pockets.findByAccountAndName(account, name).orElseGet(() -> pockets.save(new Pocket(account, name)));
    }

    /** Only a shared pocket gets money from others, so with a single one it is clear which. Otherwise it is not known. */
    void giveOthersRowsToTheSharedPocket(BankAccount account) {
        List<Pocket> shared = pockets.findByAccountAndSharedTrue(account);
        transactions.giveOthersRowsTo(shared.size() == 1 ? shared.get(0) : null, account);
    }

    static String clean(String text) {
        return text.replaceAll("[\\p{Cntrl}\\s]+", " ").strip();
    }
}
