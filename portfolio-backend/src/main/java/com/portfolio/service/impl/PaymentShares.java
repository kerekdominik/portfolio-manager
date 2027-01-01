package com.portfolio.service.impl;

import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.enums.CategoryType;
import com.portfolio.entity.enums.TransactionKind;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.stream.Stream;

/** Card payments by account and cost, to find those that money received is an equal share of without comparing each with each. */
final class PaymentShares {

    /** What is further apart fits about as often by chance. */
    static final int MOST_DAYS = 7;
    private static final List<BigDecimal> PEOPLE = Stream.of(2, 3, 4).map(BigDecimal::valueOf).toList();
    private static final BigDecimal CENT = new BigDecimal("0.01");

    private final Map<Long, NavigableMap<BigDecimal, List<BankTransaction>>> byAccount = new HashMap<>();

    PaymentShares(List<BankTransaction> payments) {
        payments.stream().filter(PaymentShares::canBeSplit).forEach(payment ->
                byAccount.computeIfAbsent(payment.getAccount().getId(), added -> new TreeMap<>())
                        .computeIfAbsent(payment.getAmount().negate(), added -> new ArrayList<>()).add(payment));
    }

    /** Own transfers and investments are none that are shared. */
    private static boolean canBeSplit(BankTransaction payment) {
        Category category = payment.getCategory();
        return payment.getKind() == TransactionKind.CARD && (category == null || category.getType() == CategoryType.SPENDING)
                && !OwnTransferService.isAlwaysOwn(payment.getAccount().getBank(), payment.getKind(), payment.getShop());
    }

    /**
     * Those that the money is a half, a third or a quarter of. A share that was rounded, up or down, is less than one unit
     * away from the exact one.
     *
     * @return the nearest first
     */
    List<BankTransaction> of(BankTransaction money, SplitBills bills) {
        NavigableMap<BigDecimal, List<BankTransaction>> byCost = byAccount.get(money.getAccount().getId());
        if (byCost == null) {
            return List.of();
        }
        BigDecimal unit = smallestUnit(money.getAccount().getCurrency());
        BigDecimal least = money.getAmount().subtract(unit);
        BigDecimal most = money.getAmount().add(unit);
        return PEOPLE.stream().flatMap(people -> byCost.subMap(least.multiply(people), false, most.multiply(people), false).values().stream())
                .flatMap(List::stream).distinct()
                .filter(payment -> isShortlyBefore(payment, money) && bills.hasLeft(payment, money.getAmount()))
                .sorted(Comparator.comparing(BankTransaction::getStartedAt).thenComparing(BankTransaction::getId).reversed()).toList();
    }

    /** What people pay each other. The bank writes two digits for forints, but nobody sends them. */
    private static BigDecimal smallestUnit(String currency) {
        return "HUF".equals(currency) ? BigDecimal.ONE : CENT;
    }

    private static boolean isShortlyBefore(BankTransaction payment, BankTransaction money) {
        return isBefore(payment, money)
                && ChronoUnit.DAYS.between(payment.getStartedAt().toLocalDate(), money.getStartedAt().toLocalDate()) <= MOST_DAYS;
    }

    /** When it was made. Money received at midnight is from a bank that gave no time, so only its day counts. */
    static boolean isBefore(BankTransaction payment, BankTransaction money) {
        return !payment.getStartedAt().isAfter(money.getStartedAt())
                || money.getStartedAt().toLocalTime().equals(LocalTime.MIDNIGHT)
                && payment.getStartedAt().toLocalDate().equals(money.getStartedAt().toLocalDate());
    }
}
