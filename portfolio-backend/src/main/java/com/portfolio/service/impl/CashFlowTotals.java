package com.portfolio.service.impl;

import com.portfolio.dto.statement.TransactionDto.Contribution;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.enums.CategoryType;
import com.portfolio.service.impl.ExchangeRateService.DayRate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/** Adds up transactions in the main currency, and counts those that cannot be. Nothing is rounded before the end. */
class CashFlowTotals {

    private static final int RATE_DIGITS = 4;
    /** The ECB publishes on working days; around Easter five days pass between two rates. */
    private static final int LONGEST_GAP = 5;

    private BigDecimal in = BigDecimal.ZERO;
    private BigDecimal spent = BigDecimal.ZERO;
    private BigDecimal invested = BigDecimal.ZERO;
    private BigDecimal fees = BigDecimal.ZERO;
    /** By the id of the category or subcategory itself, so each amount is in one only. */
    private final Map<Long, CategoryAmount> spending = new HashMap<>();
    private final Map<Long, CategoryAmount> income = new HashMap<>();
    private BigDecimal uncategorisedIn = BigDecimal.ZERO;
    private BigDecimal uncategorisedOut = BigDecimal.ZERO;
    private BigDecimal paidInByUser = BigDecimal.ZERO;
    private BigDecimal paidInByOthers = BigDecimal.ZERO;
    /** The ids of those that need one, which for money paid back is its payment. */
    private final Set<Long> withoutCategory = new HashSet<>();
    private int withoutRate;
    private int leftOut;
    private LocalDate oldRateDay;

    /** @param amount more than zero for money spent, or for money that came in as income */
    record CategoryAmount(Category category, BigDecimal amount) {
        private CategoryAmount plus(CategoryAmount other) {
            return new CategoryAmount(category, amount.add(other.amount));
        }
    }

    /**
     * @param category what it counts as, null if it has none
     * @param rate     from its currency on its day, null if it is not known
     */
    void add(BankTransaction transaction, Category category, DayRate rate) {
        if (category == null) {
            withoutCategory.add(transaction.getPaidBackFor() == null ? transaction.getId() : transaction.getPaidBackFor().getId());
            leftOut++;
            addWithoutCategory(transaction, rate);
        } else if (category.getType() == CategoryType.TRANSFER && transaction.getFee().signum() == 0) {
            // nothing to convert, so a missing rate does not matter
        } else if (addFeeOrLeaveOut(transaction, rate)) {
            addAmount(category, transaction.getAccount().isJoint(), transaction.getAmount().multiply(rate.rate()));
        }
    }

    /**
     * It is money in without being income.
     *
     * @param by   the user or others
     * @param rate from its currency on its day, null if it is not known
     */
    void addContribution(BankTransaction transaction, Contribution by, DayRate rate) {
        if (addFeeOrLeaveOut(transaction, rate)) {
            BigDecimal amount = transaction.getAmount().multiply(rate.rate());
            in = in.add(amount);
            if (by == Contribution.BY_USER) {
                paidInByUser = paidInByUser.add(amount);
            } else {
                paidInByOthers = paidInByOthers.add(amount);
            }
        }
    }

    /** @return false if it was left out, because it cannot be converted. Then its amount must not be added either */
    private boolean addFeeOrLeaveOut(BankTransaction transaction, DayRate rate) {
        if (rate == null) {
            withoutRate++;
            leftOut++;
            return false;
        }
        fees = fees.add(transaction.getFee().multiply(rate.rate()));
        noteOldRate(rate.day(), transaction.getCompletedAt().toLocalDate());
        return true;
    }

    /** Its fee is money out, as it will be once it has a category. Money paid back makes money out less, not money in more. */
    private void addWithoutCategory(BankTransaction transaction, DayRate rate) {
        if (rate == null) {
            withoutRate++;
            return;
        }
        BigDecimal amount = transaction.getAmount().multiply(rate.rate());
        boolean out = amount.signum() < 0 || transaction.getPaidBackFor() != null;
        uncategorisedIn = uncategorisedIn.add(out ? BigDecimal.ZERO : amount);
        uncategorisedOut = uncategorisedOut.subtract(out ? amount : BigDecimal.ZERO).add(transaction.getFee().multiply(rate.rate()));
        noteOldRate(rate.day(), transaction.getCompletedAt().toLocalDate());
    }

    /** Whether the rate is too old for the day, so that some must be missing. */
    static boolean isOld(LocalDate rateDay, LocalDate day) {
        return rateDay.plusDays(LONGEST_GAP).isBefore(day);
    }

    private void noteOldRate(LocalDate rateDay, LocalDate day) {
        if (isOld(rateDay, day) && (oldRateDay == null || rateDay.isAfter(oldRateDay))) {
            oldRateDay = rateDay;
        }
    }

    /**
     * @param joint  whether it is of a joint account. What is invested from there is gone for it, so it is spending
     * @param amount less than zero for money that left the account
     */
    private void addAmount(Category category, boolean joint, BigDecimal amount) {
        CategoryType type = category.getType();
        switch (joint && type == CategoryType.INVESTING ? CategoryType.SPENDING : type) {
            case INCOME -> {
                in = in.add(amount);
                income.merge(category.getId(), new CategoryAmount(category, amount), CategoryAmount::plus);
            }
            case SPENDING -> {
                spent = spent.subtract(amount);
                spending.merge(category.getId(), new CategoryAmount(category, amount.negate()), CategoryAmount::plus);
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

    /** Less what went back to them. */
    BigDecimal paidInByUser() {
        return paidInByUser;
    }

    BigDecimal paidInByOthers() {
        return paidInByOthers;
    }

    /** Money in that has no category yet, so it is in no other figure. */
    BigDecimal uncategorisedIn() {
        return uncategorisedIn;
    }

    /** Money out that has no category yet, fees included. */
    BigDecimal uncategorisedOut() {
        return uncategorisedOut;
    }

    /** How many need a category, also if only what was paid back for them is among the transactions. */
    int withoutCategory() {
        return withoutCategory.size();
    }

    /** How many are in no figure because no rate is known. */
    int withoutRate() {
        return withoutRate;
    }

    /** How many are in no figure, for either reason. */
    int leftOut() {
        return leftOut;
    }

    /** @return the newest of the rates that were too old for their transaction, null if none was */
    LocalDate oldRateDay() {
        return oldRateDay;
    }

    /** Of whole categories, the largest first. */
    List<WholeAmount> spending() {
        return WholeAmount.of(spending.values());
    }

    /** Of whole categories, the largest first. */
    List<WholeAmount> income() {
        return WholeAmount.of(income.values());
    }

    /** The figure of a category that is no subcategory. Zero without transactions. */
    WholeAmount whole(Category category) {
        return WholeAmount.of(category, partsOf(category.getId()).toList());
    }

    /** What was spent on a category with its subcategories, or on one subcategory, or came in as this income. Zero without transactions. */
    BigDecimal amount(long categoryId) {
        return partsOf(categoryId).map(CategoryAmount::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Stream<CategoryAmount> partsOf(long categoryId) {
        return Stream.of(spending, income).flatMap(amounts -> amounts.values().stream()).filter(one -> one.category().isPartOf(categoryId));
    }
}
