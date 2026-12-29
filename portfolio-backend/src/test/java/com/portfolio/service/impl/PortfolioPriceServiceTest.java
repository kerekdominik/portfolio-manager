package com.portfolio.service.impl;

import com.portfolio.entity.AssetPrice;
import com.portfolio.entity.Portfolio;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.asset.CommonAsset;
import com.portfolio.entity.asset.Crypto;
import com.portfolio.entity.asset.Stock;
import com.portfolio.repository.PortfolioAssetRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static com.portfolio.entity.enums.AssetCategory.CRYPTOCURRENCY;
import static com.portfolio.entity.enums.AssetCategory.STOCK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PortfolioPriceServiceTest {

    @Mock
    private PortfolioAssetRepository repository;
    @Mock
    private AssetPriceService prices;
    @InjectMocks
    private PortfolioPriceService service;

    private final Portfolio portfolio = new Portfolio();

    private static PortfolioAsset asset(CommonAsset commonAsset, double storedPrice) {
        PortfolioAsset portfolioAsset = new PortfolioAsset();
        portfolioAsset.setAsset(commonAsset);
        portfolioAsset.setCurrentPrice(storedPrice);
        return portfolioAsset;
    }

    private static AssetPrice price(Double value) {
        AssetPrice price = new AssetPrice();
        price.setPrice(value);
        return price;
    }

    @Test
    void savesTheNewPriceOfEveryLotOfStocksAndCoins() {
        PortfolioAsset bitcoin = asset(new Crypto("bitcoin", "Bitcoin", "btc"), 100.0);
        PortfolioAsset moreBitcoin = asset(new Crypto("bitcoin", "Bitcoin", "btc"), 100.0);
        PortfolioAsset apple = asset(new Stock("AAPL", "Apple", "NASDAQ"), 5.0);
        List<PortfolioAsset> assets = List.of(bitcoin, apple, moreBitcoin);
        when(repository.findByPortfolio(portfolio)).thenReturn(assets);
        when(prices.prices(CRYPTOCURRENCY, List.of("bitcoin"))).thenReturn(Map.of("bitcoin", price(120.0)));
        when(prices.prices(STOCK, List.of("AAPL"))).thenReturn(Map.of("AAPL", price(6.0)));

        assertEquals(assets, service.refreshPrices(portfolio));

        assertEquals(120.0, bitcoin.getCurrentPrice());
        assertEquals(120.0, moreBitcoin.getCurrentPrice());
        assertEquals(6.0, apple.getCurrentPrice());
        verify(repository).saveAll(List.of(bitcoin, apple, moreBitcoin));
    }

    @Test
    void keepsThePriceOfAnAssetNothingIsKnownAbout() {
        PortfolioAsset apple = asset(new Stock("AAPL", "Apple", "NASDAQ"), 5.0);
        when(repository.findByPortfolio(portfolio)).thenReturn(List.of(apple));
        when(prices.prices(STOCK, List.of("AAPL"))).thenReturn(Map.of("AAPL", price(null)));
        when(prices.prices(CRYPTOCURRENCY, List.of())).thenReturn(Map.of());

        service.refreshPrices(portfolio);

        assertEquals(5.0, apple.getCurrentPrice());
        verify(repository).saveAll(List.of());
    }
}
