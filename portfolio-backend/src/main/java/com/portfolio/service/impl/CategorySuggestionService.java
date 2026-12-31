package com.portfolio.service.impl;

import com.portfolio.entity.Category;
import com.portfolio.entity.enums.RememberedBy;
import com.portfolio.entity.enums.StandardCategory;
import com.portfolio.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Proposes a category for well-known shops. It counts only once the user confirms it. */
@Service
@RequiredArgsConstructor
public class CategorySuggestionService {

    private final CategoryRepository categories;

    /**
     * @param remembered what the user has said something about, also that they decide each time, which goes first
     * @return the category of those that have a suggestion
     */
    Map<CategoryKey, Category> suggest(Collection<CategoryKey> keys, Set<CategoryKey> remembered) {
        Map<CategoryKey, StandardCategory> known = new HashMap<>();
        keys.stream().filter(key -> key.by() == RememberedBy.SHOP && !remembered.contains(key) && !OwnTransferService.isRevolut(key.value()))
                .forEach(key -> KnownShops.categoryOf(key.value()).ifPresent(category -> known.put(key, category)));
        if (known.isEmpty()) {
            return Map.of();
        }
        Map<StandardCategory, Category> standard = categories.findByStandardIn(Set.copyOf(known.values())).stream()
                .collect(Collectors.toMap(Category::getStandard, category -> category));
        return known.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, shop -> standard.get(shop.getValue())));
    }
}
