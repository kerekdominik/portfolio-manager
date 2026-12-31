package com.portfolio.service.impl;

import com.portfolio.entity.Category;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** How the spending per category of one month differs from the average of others. */
final class SpendingChanges {

    private static final int CENTS = 2;

    /** @param usual the average of the other months */
    record Change(Category category, BigDecimal amount, BigDecimal usual) {
        /** Whether more or less was spent does not matter. */
        private BigDecimal size() {
            return amount.subtract(usual).abs();
        }
    }

    private SpendingChanges() {
    }

    /** @return the largest first, without the categories that stayed the same. None without a month to compare with */
    static List<Change> between(CashFlowTotals month, List<CashFlowTotals> others) {
        if (others.isEmpty()) {
            return List.of();
        }
        Map<Long, Category> categories = new HashMap<>();
        Stream.concat(Stream.of(month), others.stream()).flatMap(totals -> totals.spending().stream())
                .forEach(one -> categories.put(one.category().getId(), one.category()));
        return categories.values().stream()
                .map(category -> new Change(category, month.amount(category.getId()).setScale(CENTS, RoundingMode.HALF_UP),
                        average(others, category.getId())))
                .filter(change -> change.size().signum() != 0)
                .sorted(Comparator.comparing(Change::size).reversed().thenComparing(change -> change.category().getId())).toList();
    }

    /**
     * What was spent on a category in a month on average, or came in as this income.
     *
     * @param months at least one
     */
    static BigDecimal average(List<CashFlowTotals> months, long categoryId) {
        return months.stream().map(month -> month.amount(categoryId)).reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(months.size()), CENTS, RoundingMode.HALF_UP);
    }
}
