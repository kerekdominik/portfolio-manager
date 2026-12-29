package com.portfolio.service.impl;

import com.portfolio.dto.external.api.crypto.CurrentCryptoResponse;
import com.portfolio.entity.Portfolio;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.asset.Crypto;
import com.portfolio.entity.asset.Stock;
import com.portfolio.repository.PortfolioAssetRepository;
import com.portfolio.service.ExternalCryptoService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CryptoPriceServiceTest {

    @Mock
    private PortfolioAssetRepository portfolioAssetRepository;
    @Mock
    private ExternalCryptoService externalCryptoService;
    @InjectMocks
    private CryptoPriceService cryptoPriceService;

    private final Portfolio portfolio = new Portfolio();
    private PortfolioAsset bitcoin;
    private PortfolioAsset ethereum;
    private PortfolioAsset stock;

    @BeforeEach
    void setUp() {
        bitcoin = asset(new Crypto("bitcoin", "Bitcoin", "btc"), 100.0);
        ethereum = asset(new Crypto("ethereum", "Ethereum", "eth"), 10.0);
        stock = asset(new Stock("AAPL", "Apple", "NASDAQ"), 5.0);
    }

    @AfterEach
    void clearInterruptFlag() {
        Thread.interrupted();
    }

    private static PortfolioAsset asset(com.portfolio.entity.asset.CommonAsset commonAsset, double storedPrice) {
        PortfolioAsset portfolioAsset = new PortfolioAsset();
        portfolioAsset.setAsset(commonAsset);
        portfolioAsset.setCurrentPrice(storedPrice);
        return portfolioAsset;
    }

    @Test
    void refresh_looksUpAllCoinsAtOnceAndSavesTheNewPrices() throws Exception {
        PortfolioAsset secondBitcoinLot = asset(new Crypto("bitcoin", "Bitcoin", "btc"), 100.0);
        List<PortfolioAsset> assets = List.of(ethereum, bitcoin, stock, secondBitcoinLot);
        when(portfolioAssetRepository.findByPortfolio(portfolio)).thenReturn(assets);
        when(externalCryptoService.getCryptoPriceInUsd("bitcoin,ethereum")).thenReturn(new CurrentCryptoResponse(
                Map.of("bitcoin", Map.of("usd", 120.0), "ethereum", Map.of("usd", 8.0))));

        List<PortfolioAsset> result = cryptoPriceService.refreshPrices(portfolio);

        assertEquals(assets, result);
        assertEquals(120.0, bitcoin.getCurrentPrice());
        assertEquals(120.0, secondBitcoinLot.getCurrentPrice());
        assertEquals(8.0, ethereum.getCurrentPrice());
        assertEquals(5.0, stock.getCurrentPrice());
        verify(portfolioAssetRepository).saveAll(List.of(ethereum, bitcoin, secondBitcoinLot));
    }

    @Test
    void refresh_keepsTheStoredPriceOfACoinMissingFromTheResponse() throws Exception {
        when(portfolioAssetRepository.findByPortfolio(portfolio)).thenReturn(List.of(bitcoin, ethereum));
        when(externalCryptoService.getCryptoPriceInUsd("bitcoin,ethereum")).thenReturn(
                new CurrentCryptoResponse(Map.of("bitcoin", Map.of("usd", 120.0))));

        cryptoPriceService.refreshPrices(portfolio);

        assertEquals(10.0, ethereum.getCurrentPrice());
        verify(portfolioAssetRepository).saveAll(List.of(bitcoin));
    }

    @Test
    void refresh_keepsStoredPricesWhenTheLookupFails() throws Exception {
        when(portfolioAssetRepository.findByPortfolio(portfolio)).thenReturn(List.of(bitcoin));
        when(externalCryptoService.getCryptoPriceInUsd("bitcoin")).thenThrow(new IOException("rate limited"));

        List<PortfolioAsset> result = cryptoPriceService.refreshPrices(portfolio);

        assertEquals(List.of(bitcoin), result);
        assertEquals(100.0, bitcoin.getCurrentPrice());
        verify(portfolioAssetRepository, never()).saveAll(anyList());
    }

    @Test
    void refresh_restoresTheInterruptFlag() throws Exception {
        when(portfolioAssetRepository.findByPortfolio(portfolio)).thenReturn(List.of(bitcoin));
        when(externalCryptoService.getCryptoPriceInUsd("bitcoin")).thenThrow(new InterruptedException());

        cryptoPriceService.refreshPrices(portfolio);

        assertTrue(Thread.currentThread().isInterrupted());
    }

    @Test
    void refresh_withoutCryptoMakesNoPriceRequest() {
        when(portfolioAssetRepository.findByPortfolio(portfolio)).thenReturn(List.of(stock));

        cryptoPriceService.refreshPrices(portfolio);

        verifyNoInteractions(externalCryptoService);
    }
}
