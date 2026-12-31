package com.portfolio.service.impl;

import com.portfolio.dto.statement.TransactionDto.MissingSide;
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
import com.portfolio.service.impl.TransferMatcher.Pair;
import com.portfolio.service.impl.TransferMatcher.Side;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Recognises money moved between the accounts of a user. A pair says what its two transactions are, whatever category
 * they have. That category counts again once the pair is undone.
 */
@Service
@RequiredArgsConstructor
public class OwnTransferService {

    private final UserRepository users;
    private final BankTransactionRepository transactions;
    private final TransferPairRepository pairs;
    private final CategoryRepository categories;
    private final BankMapper mapper;

    /**
     * Pairs all transactions anew, so that it does not matter which statement was uploaded first. Exchanges and
     * payments to Revolut are own transfers also without their other side.
     */
    @Transactional
    public void recognise(User user) {
        users.lock(user.getId());
        pairAnew(user);
    }

    private void pairAnew(User user) {
        Map<List<Long>, TransferPair> found = match(user, List.of(), (one, other) -> false).stream()
                .map(pair -> new TransferPair((BankTransaction) pair.outgoing().id(), (BankTransaction) pair.incoming().id(), false))
                .collect(Collectors.toMap(OwnTransferService::ids, Function.identity()));
        Map<List<Long>, TransferPair> before = pairs.findByUserAndUndone(user, false).stream()
                .collect(Collectors.toMap(OwnTransferService::ids, Function.identity()));
        pairs.deleteAll(before.entrySet().stream().filter(pair -> !found.containsKey(pair.getKey())).map(Map.Entry::getValue).toList());
        pairs.saveAll(found.entrySet().stream().filter(pair -> !before.containsKey(pair.getKey())).map(Map.Entry::getValue).toList());
        transactions.categoriseOwnTransfers(user, standard(StandardCategory.OWN_TRANSFER));
    }

    /** The two are not paired again, but each of them can be with another one. */
    @Transactional
    public void undo(User user, long transactionId) {
        users.lock(user.getId());
        TransferPair pair = transactions.findByIdAndUser(transactionId, user)
                .flatMap(transaction -> pairs.findPairsOf(List.of(transaction)).stream().findFirst())
                .orElseThrow(() -> new NotFoundException("Transfer not found"));
        pair.setUndone(true);
        pairs.saveAndFlush(pair);
        pairAnew(user);
    }

    /** Remembers that the user does not want them to be paired. */
    void keepApart(BankTransaction one, BankTransaction other) {
        boolean outgoing = one.getAmount().signum() < 0;
        pairs.save(new TransferPair(outgoing ? one : other, outgoing ? other : one, true));
    }

    /**
     * @param added  what is not saved yet
     * @param undone what the user has undone among those
     * @return the pairs with what is saved, which has the transaction as its id, and among the added ones
     */
    List<Pair> match(User user, List<Side> added, BiPredicate<Side, Side> undone) {
        Set<List<Long>> undoneBefore = pairs.findByUserAndUndone(user, true).stream()
                .map(OwnTransferService::ids).collect(Collectors.toSet());
        List<Side> sides = Stream.concat(transactions.findPairable(user).stream().map(OwnTransferService::toSide), added.stream())
                .sorted(Comparator.comparing(Side::startedAt)).toList();
        return TransferMatcher.match(sides, (outgoing, incoming) -> undone.test(outgoing, incoming)
                || outgoing.id() instanceof BankTransaction one && incoming.id() instanceof BankTransaction other
                && undoneBefore.contains(List.of(one.getId(), other.getId())));
    }

    /** @return the other side by the id of the transaction */
    Map<Long, TransferPairDto> pairsOf(List<BankTransaction> among) {
        return among.isEmpty() ? Map.of() : bySide(pairs.findPairsOf(among));
    }

    /** @return the other side by the id of the transaction, for all transactions of the user */
    Map<Long, TransferPairDto> pairsOf(User user) {
        return bySide(pairs.findByUserAndUndone(user, false));
    }

    private Map<Long, TransferPairDto> bySide(List<TransferPair> pairsFound) {
        Map<Long, TransferPairDto> found = new HashMap<>();
        for (TransferPair pair : pairsFound) {
            Stream.of(pair.getOutgoing(), pair.getIncoming()).forEach(side ->
                    found.put(side.getId(), toDto(side.getAccount().isJoint(), pair.otherSideOf(side))));
        }
        return found;
    }

    /** @param joint whether the account of this side is joint */
    TransferPairDto toDto(boolean joint, BankTransaction otherSide) {
        return mapper.toDto(otherSide, PairType.of(joint, otherSide.getAccount().isJoint()));
    }

    /**
     * Why an own transfer has no other side.
     *
     * @param imported the imports of all accounts of the user
     */
    static MissingSide missingSide(BankTransaction transaction, List<StatementImport> imported) {
        LocalDate day = transaction.getStartedAt().toLocalDate();
        Map<Long, List<StatementImport>> byAccount = imported.stream().filter(one -> canHaveOtherSide(one.getAccount(), transaction))
                .collect(Collectors.groupingBy(one -> one.getAccount().getId()));
        boolean allHaveTheDay = byAccount.values().stream().allMatch(imports -> imports.stream()
                .anyMatch(one -> !day.isBefore(one.getFirstDay()) && !day.isAfter(one.getLastDay())));
        return allHaveTheDay ? MissingSide.OUTSIDE : MissingSide.NOT_UPLOADED;
    }

    /** An exchange stays at the bank and changes the currency. Anything else keeps the currency, and by card it goes to Revolut. */
    private static boolean canHaveOtherSide(BankAccount account, BankTransaction transaction) {
        BankAccount own = transaction.getAccount();
        if (account.getId().equals(own.getId())) {
            return false;
        }
        boolean sameCurrency = account.getCurrency().equals(own.getCurrency());
        return switch (transaction.getKind()) {
            case EXCHANGE -> !sameCurrency && account.getBank() == own.getBank();
            case CARD -> sameCurrency && account.getBank() != own.getBank();
            default -> sameCurrency;
        };
    }

    private static List<Long> ids(TransferPair pair) {
        return List.of(pair.getOutgoing().getId(), pair.getIncoming().getId());
    }

    /** @return null for a joint account, where money paid in or taken out has no category */
    Category categoryOf(PairType type) {
        return switch (type) {
            case OWN_TRANSFER -> standard(StandardCategory.OWN_TRANSFER);
            case JOINT_ACCOUNT -> standard(StandardCategory.JOINT_ACCOUNT);
            case CONTRIBUTION -> null;
        };
    }

    Category standard(StandardCategory key) {
        return categories.findByStandard(key).orElseThrow(() -> new IllegalStateException("The default category is missing: " + key));
    }

    /** Whether it can be a side of a pair. The query for the saved ones says the same. */
    static boolean canBePaired(Bank bank, TransactionKind kind, String shop) {
        return kind == TransactionKind.TRANSFER || isAlwaysOwn(bank, kind, shop);
    }

    /** Whether it is an own transfer also without its other side. */
    static boolean isAlwaysOwn(Bank bank, TransactionKind kind, String shop) {
        return kind == TransactionKind.EXCHANGE
                || kind == TransactionKind.CARD && bank == Bank.OTP && shop != null && isRevolut(shop);
    }

    /** Paid by card, this tops up an account at Revolut. */
    static boolean isRevolut(String shop) {
        return shop.toLowerCase().startsWith("revolut");
    }

    private static Side toSide(BankTransaction transaction) {
        BankAccount account = transaction.getAccount();
        return new Side(transaction, account.getId(), account.getBank(), account.getCurrency(), transaction.getStartedAt(),
                transaction.getAmount(), transaction.getKind(), transaction.isInPockets());
    }
}
