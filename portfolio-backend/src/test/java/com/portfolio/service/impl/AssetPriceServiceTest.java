package com.portfolio.service.impl;

import com.portfolio.dto.external.api.crypto.CurrentCryptoResponse;
import com.portfolio.dto.external.api.crypto.HistoricalCryptoResponse;
import com.portfolio.dto.external.api.stock.StockQuote;
import com.portfolio.entity.AssetPrice;
import com.portfolio.exception.ExternalApiException;
import com.portfolio.exception.RateLimitException;
import com.portfolio.repository.AssetPriceRepository;
import com.portfolio.service.ExternalCryptoService;
import com.portfolio.service.ExternalStockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.portfolio.entity.enums.AssetCategory.CRYPTOCURRENCY;
import static com.portfolio.entity.enums.AssetCategory.STOCK;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AssetPriceServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);
    private static final LocalDate YESTERDAY = TODAY.minusDays(1);

    @Mock
    private AssetPriceRepository repository;
    @Mock
    private ExternalStockService stocks;
    @Mock
    private ExternalCryptoService cryptos;

    private AssetPriceService service;
    private final List<AssetPrice> table = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service = new AssetPriceService(repository, stocks, cryptos,
                Clock.fixed(Instant.parse("2026-03-10T12:00:00Z"), ZoneOffset.UTC));
        lenient().when(repository.findByAssetCategoryAndExternalIdIn(any(), any())).thenAnswer(call -> table.stream()
                .filter(row -> row.getAssetCategory() == call.getArgument(0)).toList());
        lenient().when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
        lenient().when(stocks.isConfigured()).thenReturn(true);
    }

    private AssetPrice stored(String symbol, double price, LocalDate date) {
        AssetPrice row = new AssetPrice(STOCK, symbol);
        row.setPrice(price);
        row.setPriceDate(date);
        row.setCheckedOn(date);
        table.add(row);
        return row;
    }

    @Test
    void quotesAStockAtMostOnceADay() throws Exception {
        stored("AAPL", 200.0, TODAY);
        stored("MSFT", 400.0, YESTERDAY);
        when(stocks.getCurrentStockPriceInUSD("MSFT")).thenReturn(new StockQuote(410.0, YESTERDAY));

        Map<String, AssetPrice> prices = service.prices(STOCK, List.of("AAPL", "MSFT"));

        assertEquals(200.0, prices.get("AAPL").getPrice());
        assertEquals(410.0, prices.get("MSFT").getPrice());
        assertEquals(TODAY, prices.get("MSFT").getPriceDate());
        assertEquals(YESTERDAY, prices.get("MSFT").pricedOn(), "before the close the quote is yesterday's");
        verify(stocks, never()).getCurrentStockPriceInUSD("AAPL");
    }

    @Test
    void keepsTheLastPriceOfAStockThatFailsAndGoesOnWithTheRest() throws Exception {
        stored("AAPL", 200.0, YESTERDAY);
        when(stocks.getCurrentStockPriceInUSD("AAPL")).thenThrow(new IOException("boom"));
        when(stocks.getCurrentStockPriceInUSD("MSFT")).thenReturn(new StockQuote(410.0, YESTERDAY));

        Map<String, AssetPrice> prices = service.prices(STOCK, List.of("AAPL", "MSFT"));

        assertEquals(200.0, prices.get("AAPL").getPrice());
        assertEquals(YESTERDAY, prices.get("AAPL").getPriceDate());
        assertEquals(TODAY, prices.get("AAPL").getCheckedOn(), "a failed symbol is not asked again today");
        assertEquals(410.0, prices.get("MSFT").getPrice());
    }

    @Test
    void aPriceThatCannotBeStoredDoesNotStopTheRest() throws Exception {
        when(stocks.getCurrentStockPriceInUSD(anyString())).thenReturn(new StockQuote(410.0, YESTERDAY));
        when(repository.save(argThat(row -> row != null && row.getExternalId().equals("AAPL"))))
                .thenThrow(new DataIntegrityViolationException("boom"));

        Map<String, AssetPrice> prices = service.prices(STOCK, List.of("AAPL", "MSFT"));

        assertEquals(410.0, prices.get("AAPL").getPrice());
        assertEquals(410.0, prices.get("MSFT").getPrice());
    }

    @Test
    void stopsAtTheDailyLimitAndTriesAgainLater() throws Exception {
        when(stocks.getCurrentStockPriceInUSD("AAPL")).thenThrow(new RateLimitException("25 a day"));

        Map<String, AssetPrice> prices = service.prices(STOCK, List.of("AAPL", "MSFT"));

        assertNull(prices.get("AAPL").getPrice());
        assertNull(prices.get("AAPL").getCheckedOn());
        verify(stocks, never()).getCurrentStockPriceInUSD("MSFT");
    }

    @Test
    void asksNothingWithoutAnApiKey() throws Exception {
        when(stocks.isConfigured()).thenReturn(false);
        stored("AAPL", 200.0, YESTERDAY);

        Map<String, AssetPrice> prices = service.pricesWithYearStart(STOCK, List.of("AAPL"));

        assertEquals(200.0, prices.get("AAPL").getPrice());
        verify(stocks, never()).getCurrentStockPriceInUSD(anyString());
        verify(stocks, never()).getYearEndClose(anyString(), anyInt());
    }

    @Test
    void fetchesLastYearsCloseOncePerYear() throws Exception {
        stored("AAPL", 200.0, TODAY);
        when(stocks.getYearEndClose("AAPL", 2025)).thenReturn(Optional.of(160.0));

        service.pricesWithYearStart(STOCK, List.of("AAPL"));
        AssetPrice price = service.pricesWithYearStart(STOCK, List.of("AAPL")).get("AAPL");

        assertEquals(25.0, service.yearToDatePercent(price));
        verify(stocks, times(1)).getYearEndClose("AAPL", 2025);
    }

    @Test
    void hasNoYearToDateFigureWithoutBothPrices() {
        AssetPrice price = new AssetPrice(STOCK, "NEW");
        price.setPrice(10.0);

        assertNull(service.yearToDatePercent(price));
        price.setYearStartPrice(5.0);
        price.setYearStartYear(2025);
        assertNull(service.yearToDatePercent(price), "last year's starting point does not count");
    }

    @Test
    void looksUpAllCoinsInOneRequestAndTheYearStartOfEach() throws Exception {
        when(cryptos.getCryptoPriceInUsd("bitcoin,ethereum")).thenReturn(new CurrentCryptoResponse(
                Map.of("bitcoin", Map.of("usd", 120.0))));
        HistoricalCryptoResponse january = new HistoricalCryptoResponse();
        HistoricalCryptoResponse.MarketData market = new HistoricalCryptoResponse.MarketData();
        market.setCurrentPrice(Map.of("usd", 100.0));
        january.setMarketData(market);
        when(cryptos.getHistoricalPrice("bitcoin", "2026-01-01")).thenReturn(january);
        when(cryptos.getHistoricalPrice("ethereum", "2026-01-01")).thenThrow(new IOException("rate limited"));

        Map<String, AssetPrice> prices = service.pricesWithYearStart(CRYPTOCURRENCY, List.of("ethereum", "bitcoin"));

        assertEquals(20.0, service.yearToDatePercent(prices.get("bitcoin")));
        assertNull(prices.get("ethereum").getPrice());
        assertNull(prices.get("ethereum").getYearStartYear(), "a failed lookup is tried again");
    }

    @Test
    void nothingAskedForMeansNoRequests() {
        assertTrue(service.prices(CRYPTOCURRENCY, List.of()).isEmpty());
        verifyNoInteractions(cryptos);
    }

    @Test
    void anInterruptedLookupKeepsTheInterruptFlag() throws Exception {
        when(stocks.getCurrentStockPriceInUSD("AAPL")).thenThrow(new InterruptedException());

        service.prices(STOCK, List.of("AAPL"));

        assertTrue(Thread.interrupted());
    }

    @Test
    void externalErrorsNeverReachTheCaller() throws Exception {
        when(stocks.getCurrentStockPriceInUSD("AAPL")).thenThrow(new ExternalApiException("no data"));

        assertDoesNotThrow(() -> service.prices(STOCK, List.of("AAPL")));
    }
}
