package com.portfolio.service.impl;

import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.CategoryRule;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.InvestmentAccount;
import com.portfolio.entity.enums.RememberedBy;
import com.portfolio.entity.enums.TransactionKind;
import com.portfolio.exception.InvalidStatementException;
import com.portfolio.exception.NotFoundException;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.CategoryRuleRepository;
import com.portfolio.repository.TransferPairRepository;
import com.portfolio.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Gives transactions their category and remembers it for those of the same shop, partner or kind. */
@Service
@RequiredArgsConstructor
public class CategoryRuleService {

    private final UserRepository users;
    private final CategoryService categories;
    private final CategoryRuleRepository rules;
    private final BankTransactionRepository transactions;
    private final TransferPairRepository pairs;

    /**
     * @param all        also for all others of the same shop, partner or kind, past and future
     * @param investedIn needed for an investing category only
     * @return the ids of the transactions that have the category now
     */
    @Transactional
    public List<Long> correct(User user, long transactionId, long categoryId, boolean all, InvestmentAccount investedIn) {
        users.lock(user.getId());
        BankTransaction transaction = transactions.findByIdAndUser(transactionId, user)
                .orElseThrow(() -> new NotFoundException("Transaction not found"));
        if (!transactions.findMoves(List.of(transaction)).isEmpty()) {
            throw new InvalidStatementException("Money moved to or from a pocket has no category");
        }
        if (!pairs.findPairsOf(List.of(transaction)).isEmpty()) {
            throw new InvalidStatementException("This is a transfer between your accounts. Undo that before choosing a category");
        }
        if (transaction.getPaidBackFor() != null) {
            throw new InvalidStatementException("This was paid back for a payment and has its category. Undo that before choosing another one");
        }
        CategoryChoice choice = CategoryChoice.of(categories.available(user, categoryId), investedIn);
        CategoryKey key = CategoryKey.of(transaction);
        if (all && key != null) {
            return remember(user, key, choice);
        }
        give(transaction, choice);
        return List.of(transactionId);
    }

    /** @return the ids of the saved transactions that have the category now. Money paid back for a payment gets it, but has that of the payment */
    List<Long> remember(User user, CategoryKey key, CategoryChoice choice) {
        save(user, key, choice);
        List<BankTransaction> same = same(user, key);
        same.forEach(transaction -> give(transaction, choice));
        return same.stream().filter(transaction -> transaction.getPaidBackFor() == null).map(BankTransaction::getId).toList();
    }

    /** Remembers a suggestion the user left as it was. What already has a category keeps it. */
    void confirm(User user, CategoryKey key, CategoryChoice suggested) {
        save(user, key, suggested);
        same(user, key).stream().filter(transaction -> transaction.getCategory() == null).forEach(transaction -> give(transaction, suggested));
    }

    /** Only for what comes later. With no category the user decides each time. */
    void save(User user, CategoryKey key, CategoryChoice choice) {
        if (choice.category() == null && key.by() == RememberedBy.KIND) {
            throw new InvalidStatementException("Only a shop or a partner can be decided each time");
        }
        CategoryRule rule = find(user, key).orElseGet(() -> new CategoryRule(user, key.by(), key.value(), choice.category()));
        rule.setCategory(choice.category());
        rule.setInvestedIn(choice.investedIn());
        rules.save(rule);
    }

    void forget(User user, CategoryKey key) {
        find(user, key).ifPresent(rules::delete);
    }

    private Optional<CategoryRule> find(User user, CategoryKey key) {
        return rules.findByUserAndRememberedByAndRememberedValue(user, key.by(), key.value());
    }

    /** The shops and partners for which nothing is filled in. */
    Set<CategoryKey> decidedEachTime(User user) {
        return rules.findByUser(user).stream().filter(rule -> rule.getCategory() == null).map(CategoryKey::of).collect(Collectors.toSet());
    }

    /** What is remembered. Without a category the user decides each time. */
    Map<CategoryKey, CategoryChoice> rules(User user) {
        return rules.findByUser(user).stream().collect(Collectors.toMap(CategoryKey::of,
                rule -> new CategoryChoice(rule.getCategory(), rule.getInvestedIn())));
    }

    static void give(BankTransaction transaction, CategoryChoice choice) {
        transaction.setCategory(choice.category());
        transaction.setInvestedIn(choice.investedIn());
    }

    /** The saved ones, without moves to or from a pocket, which have no category. */
    List<BankTransaction> same(User user, CategoryKey key) {
        Function<String, List<BankTransaction>> find = switch (key.by()) {
            case SHOP -> shop -> transactions.findByShop(user, shop);
            case PARTNER_SENT, PARTNER_RECEIVED -> partner -> transactions.findByPartner(user, partner);
            case KIND -> kind -> transactions.findByKind(user, TransactionKind.valueOf(kind));
        };
        // a partner has two keys
        List<BankTransaction> same = find.apply(key.value()).stream().filter(transaction -> key.equals(CategoryKey.of(transaction))).toList();
        Set<Long> moves = same.isEmpty() ? Set.of() : transactions.findMoves(same);
        return same.stream().filter(transaction -> !moves.contains(transaction.getId())).toList();
    }
}
