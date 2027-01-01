package com.portfolio.service.impl;

import com.portfolio.entity.HoldingSnapshot;
import com.portfolio.entity.ManualSale;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.User;
import com.portfolio.repository.HoldingSnapshotRepository;
import com.portfolio.repository.ManualSaleRepository;
import com.portfolio.repository.PortfolioAssetRepository;
import com.portfolio.service.impl.PortfolioHistory.Purchase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Finds what the portfolio of a user was made of on some days. */
@Component
@RequiredArgsConstructor
class PortfolioHistories {

    private final HoldingSnapshotRepository savedDays;
    private final ManualSaleRepository sales;
    private final PortfolioAssetRepository holdings;

    /**
     * @param cashSince the first day with bank data, null without any
     * @param days      those that will be asked for
     */
    PortfolioHistory of(User user, LocalDate cashSince, Collection<LocalDate> days) {
        List<ManualSale> sold = sales.findByUserOrderById(user);
        Map<Long, List<ManualSale>> salesOfHolding = sold.stream().collect(Collectors.groupingBy(ManualSale::getHoldingId));
        Map<Long, Purchase> purchases = new HashMap<>();
        // of a holding that is gone only its sales still tell, the last one what the user corrected before
        sold.forEach(sale -> purchases.put(sale.getHoldingId(), new Purchase(sale.getPurchaseDate(), sale.getPurchasePrice(),
                quantity(salesOfHolding.get(sale.getHoldingId())), sale.isPaidFromOutside())));
        for (PortfolioAsset holding : holdings.findByPortfolioUser(user)) {
            purchases.put(holding.getId(), new Purchase(holding.getPurchaseDate(), BigDecimal.valueOf(holding.getPriceWhenBought()),
                    BigDecimal.valueOf(holding.getQuantity()).add(quantity(salesOfHolding.getOrDefault(holding.getId(), List.of()))),
                    holding.isPaidFromOutside()));
        }
        Map<LocalDate, List<HoldingSnapshot>> lastSaved = days.stream().distinct()
                .collect(Collectors.toMap(Function.identity(), day -> savedDays.findLastUntil(user, day)));
        LocalDate since = savedDays.findFirstDay().orElse(null);
        LocalDate trackedFrom = Stream.of(since, cashSince).filter(Objects::nonNull).min(Comparator.naturalOrder()).orElse(null);
        return new PortfolioHistory(since, trackedFrom, savedDays.findFirstWithPrice(user), lastSaved,
                purchases, salesOfHolding);
    }

    private static BigDecimal quantity(List<ManualSale> sold) {
        return sold.stream().map(ManualSale::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
