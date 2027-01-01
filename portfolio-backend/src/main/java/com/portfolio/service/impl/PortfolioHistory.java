package com.portfolio.service.impl;

import com.portfolio.entity.HoldingSnapshot;
import com.portfolio.entity.ManualSale;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * What a user held on some days, from the saved days. A purchase counts from its own day on at what it cost, until it is saved
 * for the first time: that is when the money left the bank. Only what was bought before anything was tracked was owned already.
 *
 * @param since       the first saved day of the app, null if there is none
 * @param trackedFrom the first day with a saved day or with bank data, null without any
 * @param first       the first saved day with a price of each holding
 * @param lastSaved   for each day that can be asked for, the last saved day of each holding until then
 * @param purchases   by the id of the holding
 * @param sales       by the id of the holding
 */
record PortfolioHistory(LocalDate since, LocalDate trackedFrom, List<HoldingSnapshot> first, Map<LocalDate, List<HoldingSnapshot>> lastSaved,
                        Map<Long, Purchase> purchases, Map<Long, List<ManualSale>> sales) {

    /**
     * @param day      null if it is not known
     * @param quantity what was bought, so also what was sold since
     */
    record Purchase(LocalDate day, BigDecimal price, BigDecimal quantity, boolean paidFromOutside) {
        BigDecimal cost() {
            return price.multiply(quantity);
        }
    }

    record Value(BigDecimal amount, String currency, LocalDate day) {
    }

    boolean isKnownOn(LocalDate day) {
        return since != null && !day.isBefore(since);
    }

    /** Whether the money for it can be found. A bank can have booked it a few days later, when the tracking had begun. */
    boolean isTracked(Purchase purchase) {
        return purchase != null && purchase.day() != null && trackedFrom != null
                && !purchase.day().plusDays(AccountMoney.DAYS_LATE).isBefore(trackedFrom);
    }

    boolean isTracked(ManualSale sale) {
        return trackedFrom != null && !sale.getDay().isBefore(trackedFrom);
    }

    List<Value> on(LocalDate day) {
        Stream<Value> saved = lastSaved.get(day).stream().filter(one -> one.getPrice() != null)
                .map(one -> new Value(quantity(one, day).multiply(one.getPrice()), one.getPriceCurrency(), day));
        Stream<Value> notSavedYet = purchases.keySet().stream().filter(id -> countsAtCost(id, day)).map(id -> {
            Purchase purchase = purchases.get(id);
            return atCost(purchase, purchase.quantity().subtract(sold(id, day)), day);
        });
        return Stream.concat(saved, notSavedYet).toList();
    }

    /**
     * What was owned already when it was added on one of the days after the first and until the second one. What was sold of
     * it before it was saved is part of that, at the price it was sold for. A purchase has counted at its cost before, so for
     * one from before the first saved day it is only what it was worth more or less when it was added.
     */
    List<Value> newlyTracked(LocalDate after, LocalDate until) {
        Predicate<LocalDate> within = day -> day.isAfter(after) && !day.isAfter(until) && since != null && day.isAfter(since);
        Stream<Value> added = first.stream().filter(one -> within.test(one.getDay()))
                .flatMap(one -> newlyTracked(one.getHoldingId(), one.getQuantity(), one.getPrice(), one.getPriceCurrency(), one.getDay()));
        Stream<Value> soldBeforeSaved = sales.values().stream().flatMap(List::stream)
                .filter(sale -> within.test(sale.getDay()) && isBeforeSaved(sale))
                .flatMap(sale -> newlyTracked(sale.getHoldingId(), sale.getQuantity(), sale.getPrice(), sale.getPriceCurrency(), sale.getDay()));
        return Stream.concat(added, soldBeforeSaved).toList();
    }

    private Stream<Value> newlyTracked(Long holdingId, BigDecimal quantity, BigDecimal price, String currency, LocalDate day) {
        Value worth = new Value(quantity.multiply(price), currency, day);
        Purchase purchase = purchases.get(holdingId);
        if (!isTracked(purchase)) {
            return Stream.of(worth);
        }
        return purchase.day().isBefore(since) ? Stream.of(worth, atCost(purchase, quantity.negate(), day)) : Stream.empty();
    }

    /** How many holdings of that day are in no figure, because they never had a price until then. */
    int withoutPrice(LocalDate day) {
        return (int) lastSaved.get(day).stream().filter(one -> one.getPrice() == null && !countsAtCost(one.getHoldingId(), day)
                && quantity(one, day).signum() > 0).count();
    }

    /** Whether it was bought by then, but has its first saved day with a price only later or not yet. */
    private boolean countsAtCost(Long holdingId, LocalDate day) {
        Purchase purchase = purchases.get(holdingId);
        LocalDate firstDay = firstDay(holdingId);
        return isTracked(purchase) && !purchase.day().isAfter(day) && (firstDay == null || firstDay.isAfter(day));
    }

    private static Value atCost(Purchase purchase, BigDecimal quantity, LocalDate day) {
        return new Value(quantity.multiply(purchase.price()), HoldingSnapshotJob.PRICE_CURRENCY, day);
    }

    /** @return null if it was never saved with a price */
    private LocalDate firstDay(Long holdingId) {
        return first.stream().filter(one -> one.getHoldingId().equals(holdingId)).map(HoldingSnapshot::getDay).findFirst().orElse(null);
    }

    private boolean isBeforeSaved(ManualSale sale) {
        LocalDate firstDay = firstDay(sale.getHoldingId());
        return firstDay == null || !sale.getDay().isAfter(firstDay);
    }

    private BigDecimal sold(Long holdingId, LocalDate until) {
        return sales.getOrDefault(holdingId, List.of()).stream().filter(sale -> !sale.getDay().isAfter(until)).map(ManualSale::getQuantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** A saved day has what was held at its end, so sales between the two days are taken off or put back. */
    private BigDecimal quantity(HoldingSnapshot saved, LocalDate day) {
        BigDecimal quantity = saved.getQuantity();
        for (ManualSale sale : sales.getOrDefault(saved.getHoldingId(), List.of())) {
            boolean after = sale.getDay().isAfter(saved.getDay());
            if (after && !sale.getDay().isAfter(day)) {
                quantity = quantity.subtract(sale.getQuantity());
            } else if (!after && sale.getDay().isAfter(day)) {
                quantity = quantity.add(sale.getQuantity());
            }
        }
        return quantity;
    }
}
