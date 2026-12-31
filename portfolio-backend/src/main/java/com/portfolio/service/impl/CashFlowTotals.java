package com.portfolio.service.impl;

import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.enums.CategoryType;
import com.portfolio.service.impl.ExchangeRateService.DayRate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Adds up transactions in the main currency, and counts those that cannot be. Nothing is rounded before the end. */
class CashFlowTotals {

    private static final int RATE_DIGITS = 4;
    /** The ECB publishes on working days; around Easter five days pass between two rates. */
    private static final int LONGEST_GAP = 5;

    private BigDecimal in = BigDecimal.ZERO;
    private BigDecimal spent = BigDecimal.ZERO;
    private BigDecimal invested = BigDecimal.ZERO;
    private BigDecimal fees = BigDecimal.ZERO;
    private final Map<Long, Spending> spending = new HashMap<>();
    private BigDecimal uncategorisedIn = BigDecimal.ZERO;
    private BigDecimal uncategorisedOut = BigDecimal.ZERO;
    private int withoutCategory;
    private int withoutRate;
    private LocalDate oldRateDay;

    /** @param amount more than zero for money spent */
    record Spending(Category category, BigDecimal amount) {
        private Spending plus(Spending other) {
            return new Spending(category, amount.add(other.amount));
        }
    }

    /**
     * @param category what it counts as, null if it has none
     * @param rate     from its currency on its day, null if it is not known
     */
    void add(BankTransaction transaction, Category category, DayRate rate) {
        if (category == null) {
            withoutCategory++;
            addWithoutCategory(transaction, rate);
        } else if (category.getType() == CategoryType.TRANSFER && transaction.getFee().signum() == 0) {
            // nothing to convert, so a missing rate does not matter
        } else if (rate == null) {
            withoutRate++;
        } else {
            addAmount(category, transaction.getAmount().multiply(rate.rate()));
            fees = fees.add(transaction.getFee().multiply(rate.rate()));
            noteOldRate(rate.day(), transaction.getCompletedAt().toLocalDate());
        }
    }

    /** Its fee is money out, as it will be once it has a category. */
    private void addWithoutCategory(BankTransaction transaction, DayRate rate) {
        if (rate == null) {
            withoutRate++;
            return;
        }
        BigDecimal amount = transaction.getAmount().multiply(rate.rate());
        uncategorisedIn = uncategorisedIn.add(amount.max(BigDecimal.ZERO));
        uncategorisedOut = uncategorisedOut.subtract(amount.min(BigDecimal.ZERO)).add(transaction.getFee().multiply(rate.rate()));
        noteOldRate(rate.day(), transaction.getCompletedAt().toLocalDate());
    }

    private void noteOldRate(LocalDate rateDay, LocalDate day) {
        boolean old = rateDay.plusDays(LONGEST_GAP).isBefore(day);
        if (old && (oldRateDay == null || rateDay.isAfter(oldRateDay))) {
            oldRateDay = rateDay;
        }
    }

    /** @param amount less than zero for money that left the account */
    private void addAmount(Category category, BigDecimal amount) {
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

    /** Money in that has no category yet, so it is in no other figure. */
    BigDecimal uncategorisedIn() {
        return uncategorisedIn;
    }

    /** Money out that has no category yet, fees included. */
    BigDecimal uncategorisedOut() {
        return uncategorisedOut;
    }

    /** How many have no category. */
    int withoutCategory() {
        return withoutCategory;
    }

    /** How many are in no figure because no rate is known. */
    int withoutRate() {
        return withoutRate;
    }

    /** @return the newest of the rates that were too old for their transaction, null if none was */
    LocalDate oldRateDay() {
        return oldRateDay;
    }

    /** The largest first. */
    List<Spending> spending() {
        return spending.values().stream().sorted(Comparator.comparing(Spending::amount).reversed()
                .thenComparing(one -> one.category().getId())).toList();
    }
}
