package com.portfolio.service.impl;

import com.portfolio.dto.external.api.crypto.CurrentCryptoResponse;
import com.portfolio.dto.external.api.crypto.HistoricalCryptoResponse;
import com.portfolio.dto.external.api.stock.StockQuote;
import com.portfolio.entity.AssetPrice;
import com.portfolio.entity.enums.AssetCategory;
import com.portfolio.exception.RateLimitException;
import com.portfolio.repository.AssetPriceRepository;
import com.portfolio.service.ExternalCryptoService;
import com.portfolio.service.ExternalStockService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The stored price of each stock and coin, refreshed when asked for. A stock is quoted at most once a day,
 * because the free Alpha Vantage plan allows about 25 requests; coins are fetched together.
 * A failed lookup never reaches the caller, who gets the last known price.
 * <p>
 * Synchronized so that pages loading several things at once neither spend the quota twice
 * nor insert the same row twice.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AssetPriceService {

    private final AssetPriceRepository repository;
    private final ExternalStockService stocks;
    private final ExternalCryptoService cryptos;
    private final Clock clock;

    /** @return a row per id, in the order given; its price is null while none is known */
    public synchronized Map<String, AssetPrice> prices(AssetCategory category, Collection<String> ids) {
        Map<String, AssetPrice> rows = load(category, ids);
        if (category == AssetCategory.STOCK) {
            refreshStocks(rows);
        } else {
            refreshCoins(rows);
        }
        return rows;
    }

    /** Like {@link #prices}, also making sure the starting price of this year is known. */
    public synchronized Map<String, AssetPrice> pricesWithYearStart(AssetCategory category, Collection<String> ids) {
        Map<String, AssetPrice> rows = prices(category, ids);
        if (category == AssetCategory.STOCK) {
            fetchStockYearStarts(rows);
        } else {
            fetchCoinYearStarts(rows);
        }
        return rows;
    }

    /** @return the change since the start of this year in percent, or null if it cannot be told */
    public Double yearToDatePercent(AssetPrice price) {
        boolean thisYear = price.getYearStartYear() != null && price.getYearStartYear() == today().getYear();
        if (!thisYear || price.getPrice() == null || price.getYearStartPrice() == null || price.getYearStartPrice() == 0) {
            return null;
        }
        return (price.getPrice() - price.getYearStartPrice()) / price.getYearStartPrice() * 100;
    }

    private Map<String, AssetPrice> load(AssetCategory category, Collection<String> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<String, AssetPrice> stored = repository.findByAssetCategoryAndExternalIdIn(category, ids).stream()
                .collect(Collectors.toMap(AssetPrice::getExternalId, Function.identity()));
        Map<String, AssetPrice> rows = new LinkedHashMap<>();
        ids.forEach(id -> rows.put(id, stored.getOrDefault(id, new AssetPrice(category, id))));
        return rows;
    }

    private void refreshStocks(Map<String, AssetPrice> rows) {
        if (rows.isEmpty() || !stocks.isConfigured()) {
            return;
        }
        LocalDate today = today();
        for (AssetPrice row : rows.values()) {
            if (today.equals(row.getCheckedOn())) {
                continue;
            }
            try {
                StockQuote quote = stocks.getCurrentStockPriceInUSD(row.getExternalId());
                row.setPrice(quote.price());
                row.setTradingDay(quote.tradingDay());
                row.setPriceDate(today);
            } catch (RateLimitException e) {
                log.warn("Alpha Vantage limit reached, keeping the stored stock prices: {}", e.getMessage());
                return;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (IOException | RuntimeException e) {
                log.warn("Could not fetch the price of {}", row.getExternalId(), e);
            }
            row.setCheckedOn(today);
            store(row);
        }
    }

    private void store(AssetPrice row) {
        try {
            repository.save(row);
        } catch (RuntimeException e) {
            log.error("Could not store the price of {}, going on with the rest", row.getExternalId(), e);
        }
    }

    private void fetchStockYearStarts(Map<String, AssetPrice> rows) {
        if (rows.isEmpty() || !stocks.isConfigured()) {
            return;
        }
        LocalDate today = today();
        for (AssetPrice row : rows.values()) {
            if (hasThisYearsStart(row) || today.equals(row.getYearStartCheckedOn())) {
                continue;
            }
            try {
                row.setYearStartPrice(stocks.getYearEndClose(row.getExternalId(), today.getYear() - 1).orElse(null));
                row.setYearStartYear(today.getYear());
            } catch (RateLimitException e) {
                log.warn("Alpha Vantage limit reached, year-to-date figures will follow: {}", e.getMessage());
                return;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (IOException | RuntimeException e) {
                log.warn("Could not fetch last year's close of {}", row.getExternalId(), e);
            }
            row.setYearStartCheckedOn(today);
            repository.save(row);
        }
    }

    private void refreshCoins(Map<String, AssetPrice> rows) {
        if (rows.isEmpty()) {
            return;
        }
        try {
            CurrentCryptoResponse response = cryptos.getCryptoPriceInUsd(
                    rows.keySet().stream().sorted().collect(Collectors.joining(",")));
            for (AssetPrice row : rows.values()) {
                Double price = response.getPriceInUSD(row.getExternalId());
                if (price != null) {
                    row.setPrice(price);
                    row.setPriceDate(today());
                    repository.save(row);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            log.warn("Could not fetch crypto prices, keeping the stored ones", e);
        }
    }

    private void fetchCoinYearStarts(Map<String, AssetPrice> rows) {
        int year = today().getYear();
        for (AssetPrice row : rows.values()) {
            if (hasThisYearsStart(row)) {
                continue;
            }
            try {
                // CoinGecko dates a day by its first moment, so 1 January is where the old year closed
                HistoricalCryptoResponse response = cryptos.getHistoricalPrice(row.getExternalId(), year + "-01-01");
                if (response.getMarketData() != null && response.getMarketData().getPriceInUSD() != null) {
                    row.setYearStartPrice(response.getMarketData().getPriceInUSD());
                    row.setYearStartYear(year);
                    repository.save(row);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (IOException | RuntimeException e) {
                log.warn("Could not fetch this year's starting price of {}", row.getExternalId(), e);
            }
        }
    }

    private boolean hasThisYearsStart(AssetPrice row) {
        return row.getYearStartYear() != null && row.getYearStartYear() == today().getYear();
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }
}
