package com.portfolio.service.impl;

import com.portfolio.entity.HoldingSnapshot;
import com.portfolio.entity.ManualSale;
import com.portfolio.entity.PortfolioAsset;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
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
        Stream<Value> enteredLater = first.stream().filter(one -> one.getDay().isAfter(day) && isPurchase(one) && !boughtAfter(one, day))
                .map(one -> new Value(quantity(one, day).multiply(purchases.get(one.getHoldingId()).price()),
                        HoldingSnapshotJob.PRICE_CURRENCY, day));
        return Stream.concat(saved, enteredLater).toList();
    }

    /** What was owned already when it was added on one of the days after the first and until the second one. */
    List<Value> newlyTracked(LocalDate after, LocalDate until) {
        return first.stream().filter(one -> one.getDay().isAfter(after) && !one.getDay().isAfter(until))
                .filter(one -> one.getDay().isAfter(since) && !isPurchase(one))
                .map(one -> new Value(one.getQuantity().multiply(one.getPrice()), one.getPriceCurrency(), one.getDay())).toList();
    }

    /** How many holdings of that day never had a price until then. */
    int withoutPrice(LocalDate day) {
        return (int) lastSaved.get(day).stream().filter(one -> one.getPrice() == null && quantity(one, day).signum() > 0).count();
    }

    /** The money for it left the bank while both sides were tracked. */
    private boolean isPurchase(HoldingSnapshot firstSaved) {
        Purchase purchase = purchases.get(firstSaved.getHoldingId());
        return purchase != null && purchase.day() != null && cashSince != null
                && !purchase.day().isBefore(since) && !purchase.day().isBefore(cashSince);
    }

    private boolean boughtAfter(HoldingSnapshot saved, LocalDate day) {
        return purchases.get(saved.getHoldingId()).day().isAfter(day);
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
