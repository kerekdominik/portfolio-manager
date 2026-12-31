package com.portfolio.service.impl;

import com.portfolio.entity.AssetPrice;
import com.portfolio.entity.HoldingSnapshot;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.enums.AssetCategory;
import com.portfolio.repository.HoldingSnapshotRepository;
import com.portfolio.repository.PortfolioAssetRepository;
import com.portfolio.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Saves every holding of every user each night, because past values cannot be worked out afterwards (ADR 0001). */
@Slf4j
@Component
@RequiredArgsConstructor
public class HoldingSnapshotJob {

    /** Both price providers are asked for US dollars, and prices are entered in them. */
    static final String PRICE_CURRENCY = "USD";

    private final PortfolioAssetRepository holdings;
    private final HoldingSnapshotRepository snapshots;
    private final AssetPriceService assetPriceService;
    private final Clock clock;
    private final UserRepository users;
    private final TransactionTemplate transaction;

    @Scheduled(cron = "${app.holding-snapshot.cron:0 30 23 * * *}")
    public void run() {
        LocalDate day = LocalDate.now(clock);
        List<PortfolioAsset> all = holdings.findAll();
        int saved = 0;
        for (AssetCategory category : AssetCategory.values()) {
            saved += saveAll(category, day, all.stream()
                    .filter(holding -> PortfolioPriceService.category(holding) == category).toList());
        }
        log.info("Saved {} of {} holdings for {}", saved, all.size(), day);
    }

    private int saveAll(AssetCategory category, LocalDate day, List<PortfolioAsset> ofCategory) {
        Map<String, AssetPrice> prices;
        try {
            // all users together, so that a shared asset is asked for once
            prices = assetPriceService.prices(category,
                    ofCategory.stream().map(PortfolioPriceService::externalId).distinct().sorted().toList());
        } catch (RuntimeException e) {
            // not saved without a price, because one may be known
            log.error("Could not look up the prices of {}, its holdings are not saved for {}", category, day, e);
            return 0;
        }
        int saved = 0;
        for (PortfolioAsset holding : ofCategory) {
            try {
                AssetPrice price = prices.get(PortfolioPriceService.externalId(holding));
                transaction.executeWithoutResult(status -> saveIfStillHeld(holding, day, price));
                saved++;
            } catch (RuntimeException e) {
                log.error("Could not save holding {} for {}", holding.getId(), day, e);
            }
        }
        return saved;
    }

    /** The holding is read again, because it can be changed or sold while the prices are looked up. */
    private void saveIfStillHeld(PortfolioAsset holding, LocalDate day, AssetPrice price) {
        users.lock(holding.getPortfolio().getUser().getId());
        holdings.findById(holding.getId()).ifPresent(current -> save(current, day, price));
    }

    private void save(PortfolioAsset holding, LocalDate day, AssetPrice price) {
        HoldingSnapshot snapshot = snapshots.findByHoldingIdAndDay(holding.getId(), day)
                .orElseGet(() -> new HoldingSnapshot(holding.getId(), day));
        snapshot.setUser(holding.getPortfolio().getUser());
        snapshot.setAsset(holding.getAsset());
        snapshot.setQuantity(BigDecimal.valueOf(holding.getQuantity()));
        if (price.getPrice() != null) {
            snapshot.setPrice(BigDecimal.valueOf(price.getPrice()));
            snapshot.setPriceCurrency(PRICE_CURRENCY);
            snapshot.setPriceDate(price.pricedOn());
        }
        snapshots.save(snapshot);
    }
}
