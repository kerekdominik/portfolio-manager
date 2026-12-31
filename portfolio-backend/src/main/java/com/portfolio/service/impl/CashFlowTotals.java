package com.portfolio.service.impl;

import com.portfolio.entity.Category;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Adds up converted transactions. Nothing is rounded before the end. */
class CashFlowTotals {

    private static final int RATE_DIGITS = 4;

    private BigDecimal in = BigDecimal.ZERO;
    private BigDecimal spent = BigDecimal.ZERO;
    private BigDecimal invested = BigDecimal.ZERO;
    private BigDecimal fees = BigDecimal.ZERO;
    private final Map<Long, Spending> spending = new HashMap<>();

    /** @param amount more than zero for money spent */
    record Spending(Category category, BigDecimal amount) {
        private Spending plus(Spending other) {
            return new Spending(category, amount.add(other.amount));
        }
    }

    /** @param amount less than zero for money that left the account */
    void add(Category category, BigDecimal amount) {
        switch (category.getType()) {
            case INCOME -> in = in.add(amount);
            case SPENDING -> {
                spent = spent.subtract(amount);
                spending.merge(category.getId(), new Spending(category, amount.negate()), Spending::plus);
            }
            case INVESTING -> invested = invested.subtract(amount);
            case TRANSFER -> {
                // neither income nor spending
            }
        }
    }

    void addFee(BigDecimal fee) {
        fees = fees.add(fee);
    }

    BigDecimal in() {
        return in;
    }

    BigDecimal out() {
        return spent.add(fees);
    }

    BigDecimal saved() {
        return in.subtract(out());
    }

    /** @return null without income */
    BigDecimal savingsRate() {
        return in.signum() > 0 ? saved().divide(in, RATE_DIGITS, RoundingMode.HALF_UP) : null;
    }

    BigDecimal invested() {
        return invested;
    }

    BigDecimal fees() {
        return fees;
    }

    /** The largest first. */
    List<Spending> spending() {
        return spending.values().stream().sorted(Comparator.comparing(Spending::amount).reversed()
                .thenComparing(one -> one.category().getId())).toList();
    }
}
