package com.portfolio.service.impl;

import com.portfolio.dto.external.api.crypto.CurrentCryptoResponse;
import com.portfolio.entity.Portfolio;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.asset.Crypto;
import com.portfolio.repository.PortfolioAssetRepository;
import com.portfolio.service.ExternalCryptoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Keeps the stored crypto prices current, so that every view of a portfolio calculates from the same numbers.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CryptoPriceService {

    private final PortfolioAssetRepository portfolioAssetRepository;
    private final ExternalCryptoService externalCryptoService;

    /**
     * Fetches the live price of every coin in the portfolio in one request and saves it.
     * If the lookup fails, the last stored prices are kept.
     *
     * @return all assets of the portfolio, stocks included
     */
    public List<PortfolioAsset> refreshPrices(Portfolio portfolio) {
        List<PortfolioAsset> assets = portfolioAssetRepository.findByPortfolio(portfolio);
        String coinIds = assets.stream()
                .filter(asset -> asset.getAsset() instanceof Crypto)
                .map(CryptoPriceService::coinId)
                .distinct()
                .sorted()
                .collect(Collectors.joining(","));

        if (!coinIds.isEmpty()) {
            try {
                save(assets, externalCryptoService.getCryptoPriceInUsd(coinIds));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("Interrupted while fetching crypto prices, keeping the stored ones");
            } catch (IOException e) {
                log.warn("Could not fetch crypto prices, keeping the stored ones", e);
            }
        }
        return assets;
    }

    private void save(List<PortfolioAsset> assets, CurrentCryptoResponse prices) {
        List<PortfolioAsset> changed = new ArrayList<>();
        for (PortfolioAsset asset : assets) {
            if (asset.getAsset() instanceof Crypto) {
                Double price = prices.getPriceInUSD(coinId(asset));
                if (price != null && price != asset.getCurrentPrice()) {
                    asset.setCurrentPrice(price);
                    changed.add(asset);
                }
            }
        }
        portfolioAssetRepository.saveAll(changed);
    }

    private static String coinId(PortfolioAsset asset) {
        return ((Crypto) asset.getAsset()).getExternalId();
    }
}
