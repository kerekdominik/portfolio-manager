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

import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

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
        List<ManualSale> sold = sales.findByUser(user);
        Map<Long, Purchase> purchases = new HashMap<>();
        // of a holding that is gone only its sales still tell
        sold.forEach(sale -> purchases.put(sale.getHoldingId(), new Purchase(sale.getPurchaseDate(), sale.getPurchasePrice())));
        for (PortfolioAsset holding : holdings.findByPortfolioUser(user)) {
            purchases.put(holding.getId(), Purchase.of(holding));
        }
        Map<LocalDate, List<HoldingSnapshot>> lastSaved = days.stream().distinct()
                .collect(Collectors.toMap(Function.identity(), day -> savedDays.findLastUntil(user, day)));
        return new PortfolioHistory(savedDays.findFirstDay().orElse(null), cashSince, savedDays.findFirstWithPrice(user), lastSaved,
                purchases, sold.stream().collect(Collectors.groupingBy(ManualSale::getHoldingId)));
    }
}
