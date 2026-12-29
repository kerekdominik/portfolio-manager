package com.portfolio.service.impl;

import com.portfolio.entity.AssetPrice;
import com.portfolio.entity.Portfolio;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.asset.Crypto;
import com.portfolio.entity.enums.AssetCategory;
import com.portfolio.repository.PortfolioAssetRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Keeps the prices of the held assets current, so that every view of a portfolio calculates from the same numbers.
 */
@Service
@RequiredArgsConstructor
public class PortfolioPriceService {

    private final PortfolioAssetRepository portfolioAssetRepository;
    private final AssetPriceService assetPriceService;

    /** @return all assets of the portfolio, with the newest known prices */
    public List<PortfolioAsset> refreshPrices(Portfolio portfolio) {
        List<PortfolioAsset> assets = portfolioAssetRepository.findByPortfolio(portfolio);
        List<PortfolioAsset> changed = new ArrayList<>();
        for (AssetCategory category : AssetCategory.values()) {
            List<PortfolioAsset> ofCategory = assets.stream().filter(asset -> category(asset) == category).toList();
            Map<String, AssetPrice> prices = assetPriceService.prices(category,
                    ofCategory.stream().map(PortfolioPriceService::externalId).distinct().sorted().toList());
            for (PortfolioAsset asset : ofCategory) {
                AssetPrice price = prices.get(externalId(asset));
                if (price != null && price.getPrice() != null && price.getPrice() != asset.getCurrentPrice()) {
                    asset.setCurrentPrice(price.getPrice());
                    changed.add(asset);
                }
            }
        }
        // in the order of the portfolio, whichever category changed first
        portfolioAssetRepository.saveAll(assets.stream().filter(changed::contains).toList());
        return assets;
    }

    private static AssetCategory category(PortfolioAsset asset) {
        return asset.getAsset() instanceof Crypto ? AssetCategory.CRYPTOCURRENCY : AssetCategory.STOCK;
    }

    private static String externalId(PortfolioAsset asset) {
        return asset.getAsset() instanceof Crypto crypto ? crypto.getExternalId() : asset.getAsset().getSymbol();
    }
}
