package com.portfolio.service.impl;

import com.portfolio.entity.HoldingSnapshot;
import com.portfolio.entity.ManualSale;
import com.portfolio.entity.PortfolioAsset;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What a user held on some days, from the saved days. A holding bought after the first saved day but entered later counts
 * from its purchase on at what it cost, because that is when the money left the bank. Any other one that is added later was
 * owned already.
 *
 * @param since     the first saved day of the app, null if there is none
 * @param cashSince the first day with bank data, null without any
 * @param first     the first saved day with a price of each holding
 * @param lastSaved for each day that can be asked for, the last saved day of each holding until then
 * @param purchases by the id of the holding
 * @param sales     by the id of the holding
 */
record PortfolioHistory(LocalDate since, LocalDate cashSince, List<HoldingSnapshot> first, Map<LocalDate, List<HoldingSnapshot>> lastSaved,
                        Map<Long, Purchase> purchases, Map<Long, List<ManualSale>> sales) {

    /** @param day null if it is not known */
    record Purchase(LocalDate day, BigDecimal price) {
        static Purchase of(PortfolioAsset holding) {
            return new Purchase(holding.getPurchaseDate(), BigDecimal.valueOf(holding.getPriceWhenBought()));
        }
    }

    record Value(BigDecimal amount, String currency, LocalDate day) {
    }

    boolean isKnownOn(LocalDate day) {
        return since != null && !day.isBefore(since);
    }

    List<Value> on(LocalDate day) {
        Stream<Value> saved = lastSaved.get(day).stream().filter(one -> one.getPrice() != null)
                .map(one -> new Value(quantity(one, day).multiply(one.getPrice()), one.getPriceCurrency(), day));
        Stream<Value> enteredLater = first.stream().filter(one -> countsAtCost(one, day))
                .map(one -> atCost(one.getHoldingId(), quantity(one, day), day));
        Stream<Value> soldBeforeSaved = sales.keySet().stream().filter(id -> firstDay(id) == null && isPurchase(id) && !boughtAfter(id, day))
                .map(id -> atCost(id, soldAfter(id, day), day));
        return Stream.of(saved, enteredLater, soldBeforeSaved).flatMap(Function.identity()).toList();
    }

    /**
     * What was owned already when it was added on one of the days after the first and until the second one. What was sold of
     * it before it was saved is part of that, at the price it was sold for.
     */
    List<Value> newlyTracked(LocalDate after, LocalDate until) {
        Predicate<LocalDate> within = day -> day.isAfter(after) && !day.isAfter(until) && since != null && day.isAfter(since);
        Stream<Value> added = first.stream().filter(one -> within.test(one.getDay()) && !isPurchase(one.getHoldingId()))
                .map(one -> new Value(one.getQuantity().multiply(one.getPrice()), one.getPriceCurrency(), one.getDay()));
        Stream<Value> soldBeforeSaved = sales.values().stream().flatMap(List::stream)
                .filter(sale -> within.test(sale.getDay()) && !isPurchase(sale.getHoldingId()) && isBeforeSaved(sale))
                .map(sale -> new Value(sale.getQuantity().multiply(sale.getPrice()), sale.getPriceCurrency(), sale.getDay()));
        return Stream.concat(added, soldBeforeSaved).toList();
    }

    /** How many holdings of that day are in no figure, because they never had a price until then. */
    int withoutPrice(LocalDate day) {
        Set<Long> atCost = first.stream().filter(one -> countsAtCost(one, day)).map(HoldingSnapshot::getHoldingId).collect(Collectors.toSet());
        return (int) lastSaved.get(day).stream().filter(one -> one.getPrice() == null && !atCost.contains(one.getHoldingId())
                && quantity(one, day).signum() > 0).count();
    }

    /** Whether it was bought by then, but got its first saved day with a price only later. */
    private boolean countsAtCost(HoldingSnapshot firstSaved, LocalDate day) {
        return firstSaved.getDay().isAfter(day) && isPurchase(firstSaved.getHoldingId()) && !boughtAfter(firstSaved.getHoldingId(), day);
    }

    private Value atCost(Long holdingId, BigDecimal quantity, LocalDate day) {
        return new Value(quantity.multiply(purchases.get(holdingId).price()), HoldingSnapshotJob.PRICE_CURRENCY, day);
    }

    /** The money for it left the bank since both sides are tracked. */
    private boolean isPurchase(Long holdingId) {
        Purchase purchase = purchases.get(holdingId);
        return purchase != null && purchase.day() != null && since != null && cashSince != null
                && !purchase.day().isBefore(since) && !purchase.day().isBefore(cashSince);
    }

    private boolean boughtAfter(Long holdingId, LocalDate day) {
        return purchases.get(holdingId).day().isAfter(day);
    }

    /** @return null if it was never saved with a price */
    private LocalDate firstDay(Long holdingId) {
        return first.stream().filter(one -> one.getHoldingId().equals(holdingId)).map(HoldingSnapshot::getDay).findFirst().orElse(null);
    }

    private boolean isBeforeSaved(ManualSale sale) {
        LocalDate firstDay = firstDay(sale.getHoldingId());
        return firstDay == null || !sale.getDay().isAfter(firstDay);
    }

    private BigDecimal soldAfter(Long holdingId, LocalDate day) {
        return sales.get(holdingId).stream().filter(sale -> sale.getDay().isAfter(day)).map(ManualSale::getQuantity)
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
