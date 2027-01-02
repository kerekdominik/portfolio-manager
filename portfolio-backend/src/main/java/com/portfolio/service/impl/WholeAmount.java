package com.portfolio.service.impl;

import com.portfolio.dto.CashFlowDto.CategoryAmountDto;
import com.portfolio.entity.Category;
import com.portfolio.mapper.CategoryMapper;
import com.portfolio.service.impl.CashFlowTotals.CategoryAmount;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The figure of a category with everything in its subcategories.
 *
 * @param category      no subcategory
 * @param own           what is in the category itself
 * @param subcategories those with transactions, the largest first
 */
record WholeAmount(Category category, BigDecimal own, List<CategoryAmount> subcategories) {

    private static final int CENTS = 2;

    /**
     * @param amounts one for each category and subcategory
     * @return the largest first
     */
    static List<WholeAmount> of(Collection<CategoryAmount> amounts) {
        return amounts.stream().collect(Collectors.groupingBy(one -> one.category().whole().getId())).values().stream()
                .map(parts -> of(parts.get(0).category().whole(), parts))
                .sorted(Comparator.comparing(WholeAmount::amount).reversed().thenComparing(one -> one.category().getId())).toList();
    }

    /** @param parts none if it has no transactions */
    static WholeAmount of(Category category, Collection<CategoryAmount> parts) {
        return new WholeAmount(category,
                parts.stream().filter(one -> !one.category().isSubcategory()).map(CategoryAmount::amount).reduce(BigDecimal.ZERO, BigDecimal::add),
                parts.stream().filter(one -> one.category().isSubcategory())
                        .sorted(Comparator.comparing(CategoryAmount::amount).reversed().thenComparing(one -> one.category().getId())).toList());
    }

    BigDecimal amount() {
        return Stream.concat(Stream.of(own), subcategories.stream().map(CategoryAmount::amount)).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    CategoryAmountDto toDto(CategoryMapper mapper) {
        return mapper.toAmount(category, rounded(amount()), rounded(own),
                subcategories.stream().map(one -> mapper.toSubcategoryAmount(one.category(), rounded(one.amount()))).toList());
    }

    private static BigDecimal rounded(BigDecimal amount) {
        return amount.setScale(CENTS, RoundingMode.HALF_UP);
    }
}
