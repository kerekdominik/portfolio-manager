package com.portfolio.service.impl;

import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.CategoryRule;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.InvestmentAccount;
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
        CategoryChoice choice = CategoryChoice.of(categories.available(user, categoryId), investedIn);
        CategoryKey key = CategoryKey.of(transaction);
        if (all && key != null) {
            return remember(user, key, choice);
        }
        give(transaction, choice);
        return List.of(transactionId);
    }

    /** @return the ids of the saved transactions that have the category now */
    List<Long> remember(User user, CategoryKey key, CategoryChoice choice) {
        CategoryRule rule = rules.findByUserAndRememberedByAndRememberedValue(user, key.by(), key.value())
                .orElseGet(() -> new CategoryRule(user, key.by(), key.value(), choice.category()));
        rule.setCategory(choice.category());
        rule.setInvestedIn(choice.investedIn());
        rules.save(rule);
        List<BankTransaction> same = same(user, key);
        Set<Long> moves = same.isEmpty() ? Set.of() : transactions.findMoves(same);
        List<BankTransaction> changed = same.stream().filter(transaction -> !moves.contains(transaction.getId())).toList();
        changed.forEach(transaction -> give(transaction, choice));
        return changed.stream().map(BankTransaction::getId).toList();
    }

    Map<CategoryKey, CategoryChoice> rules(User user) {
        return rules.findByUser(user).stream().collect(Collectors.toMap(CategoryKey::of,
                rule -> new CategoryChoice(rule.getCategory(), rule.getInvestedIn())));
    }

    private static void give(BankTransaction transaction, CategoryChoice choice) {
        transaction.setCategory(choice.category());
        transaction.setInvestedIn(choice.investedIn());
    }

    private List<BankTransaction> same(User user, CategoryKey key) {
        Function<String, List<BankTransaction>> find = switch (key.by()) {
            case SHOP -> shop -> transactions.findByShop(user, shop);
            case PARTNER -> partner -> transactions.findByPartner(user, partner);
            case KIND -> kind -> transactions.findByKind(user, TransactionKind.valueOf(kind));
        };
        return find.apply(key.value());
    }
}
