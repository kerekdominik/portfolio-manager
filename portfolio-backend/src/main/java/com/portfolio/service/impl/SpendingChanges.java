package com.portfolio.service.impl;

import com.portfolio.entity.Category;
import com.portfolio.service.impl.CashFlowTotals.CategoryAmount;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
        BigDecimal count = BigDecimal.valueOf(others.size());
        Map<Long, Change> sums = new HashMap<>();
        month.spending().forEach(one -> add(sums, one, one.amount(), BigDecimal.ZERO));
        others.forEach(other -> other.spending().forEach(one -> add(sums, one, BigDecimal.ZERO, one.amount())));
        return sums.values().stream()
                .map(sum -> new Change(sum.category(), sum.amount().setScale(CENTS, RoundingMode.HALF_UP),
                        sum.usual().divide(count, CENTS, RoundingMode.HALF_UP)))
                .filter(change -> change.size().signum() != 0)
                .sorted(Comparator.comparing(Change::size).reversed().thenComparing(change -> change.category().getId())).toList();
    }

    private static void add(Map<Long, Change> sums, CategoryAmount one, BigDecimal amount, BigDecimal usual) {
        sums.merge(one.category().getId(), new Change(one.category(), amount, usual),
                (sum, more) -> new Change(sum.category(), sum.amount().add(more.amount()), sum.usual().add(more.usual())));
    }
}
