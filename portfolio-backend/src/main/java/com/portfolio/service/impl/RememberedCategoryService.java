package com.portfolio.service.impl;

import com.portfolio.dto.category.RememberedCategoryDto;
import com.portfolio.dto.category.RememberedChangeDto;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.CategoryRule;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.RememberedBy;
import com.portfolio.entity.enums.TransactionKind;
import com.portfolio.exception.NotFoundException;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.CategoryRuleRepository;
import com.portfolio.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What is remembered for shops, partners and kinds, to look at, change and forget it. */
@Service
@RequiredArgsConstructor
public class RememberedCategoryService {

    private final UserRepository users;
    private final CategoryService categories;
    private final CategoryRuleService ruleService;
    private final CategoryRuleRepository rules;
    private final BankTransactionRepository transactions;

    /** Shops by name, then partners and kinds, the one with the newest transaction first. */
    private static final Comparator<RememberedCategoryDto> ORDER = Comparator.comparing(RememberedCategoryDto::rememberedBy)
            .thenComparing(RememberedCategoryDto::shop, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
            .thenComparing(RememberedCategoryDto::lastDay, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(RememberedCategoryDto::id);

    public List<RememberedCategoryDto> list(User user) {
        List<CategoryRule> remembered = rules.findByUser(user);
        if (remembered.isEmpty()) {
            return List.of();
        }
        Map<CategoryKey, BankTransaction> newest = new HashMap<>();
        Map<CategoryKey, String> names = new HashMap<>();
        Map<CategoryKey, Integer> counts = new HashMap<>();
        for (BankTransaction transaction : transactions.findByUserNewestFirst(user)) {
            CategoryKey key = CategoryKey.of(transaction);
            if (key != null) {
                newest.putIfAbsent(key, transaction);
                if (transaction.getPartnerName() != null) {
                    names.putIfAbsent(key, transaction.getPartnerName());
                }
                counts.merge(key, 1, Integer::sum);
            }
        }
        return remembered.stream().map(rule -> toDto(rule, names.get(CategoryKey.of(rule)), newest.get(CategoryKey.of(rule)),
                        counts.getOrDefault(CategoryKey.of(rule), 0)))
                .sorted(ORDER).toList();
    }

    private static RememberedCategoryDto toDto(CategoryRule rule, String partner, BankTransaction newest, int count) {
        RememberedBy by = rule.getRememberedBy();
        Category category = rule.getCategory();
        return new RememberedCategoryDto(rule.getId(), by, by == RememberedBy.SHOP ? rule.getRememberedValue() : null, partner,
                by == RememberedBy.KIND ? TransactionKind.valueOf(rule.getRememberedValue()) : null,
                category == null ? null : category.getId(), rule.getInvestedIn(), category == null, count,
                newest == null ? null : newest.getCompletedAt().toLocalDate(), newest == null ? null : newest.getAmount(),
                newest == null ? null : newest.getAccount().getCurrency());
    }

    /** Changes the transactions that have the old category or none. Those that were given another one keep it. */
    @Transactional
    public void change(User user, long id, RememberedChangeDto change) {
        users.lock(user.getId());
        CategoryKey key = CategoryKey.of(rule(user, id));
        CategoryChoice before = ruleService.rules(user).get(key);
        if (Boolean.TRUE.equals(change.decideEachTime())) {
            ruleService.save(user, key, CategoryChoice.NONE);
            return;
        }
        CategoryChoice choice = categories.choice(user, change.categoryId(), change.investedIn());
        ruleService.save(user, key, choice);
        ruleService.same(user, key).stream()
                .filter(transaction -> transaction.getCategory() == null || hasCategoryOf(transaction, before))
                .forEach(transaction -> CategoryRuleService.give(transaction, choice));
    }

    private static boolean hasCategoryOf(BankTransaction transaction, CategoryChoice choice) {
        return choice.category() != null && transaction.getCategory().getId().equals(choice.category().getId())
                && (transaction.getInvestedIn() == null || transaction.getInvestedIn() == choice.investedIn());
    }

    @Transactional
    public void forget(User user, long id) {
        users.lock(user.getId());
        rules.delete(rule(user, id));
    }

    private CategoryRule rule(User user, long id) {
        return rules.findByIdAndUser(id, user).orElseThrow(() -> new NotFoundException("Nothing is remembered for this any more"));
    }
}
