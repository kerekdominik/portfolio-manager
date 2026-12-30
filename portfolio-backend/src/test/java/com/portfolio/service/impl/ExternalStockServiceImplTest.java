package com.portfolio.service.impl;

import com.portfolio.dto.external.api.stock.StockQuote;
import com.portfolio.entity.asset.external.StockListItem;
import com.portfolio.exception.ExternalApiException;
import com.portfolio.exception.RateLimitException;
import com.portfolio.repository.StockListItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExternalStockServiceImplTest {

    private static final String TEST_KEY = "test-key";

    @Mock
    private StockListItemRepository stockListItemRepository;

    @Mock
    private HttpClient httpClient;

    @Mock
    private HttpResponse<String> httpResponse;

    private ExternalStockServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ExternalStockServiceImpl(stockListItemRepository, httpClient, TEST_KEY);
    }

    private void givenResponse(int status, String body) throws Exception {
        doReturn(httpResponse).when(httpClient).send(any(HttpRequest.class), any());
        when(httpResponse.statusCode()).thenReturn(status);
        if (status == 200) {
            when(httpResponse.body()).thenReturn(body);
        }
    }

    private String sentUrl() throws Exception {
        ArgumentCaptor<HttpRequest> request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient).send(request.capture(), any());
        return request.getValue().uri().toString();
    }

    @Test
    void fetchAllStocks_parsesCsvAndSkipsHeaderAndIncompleteRows() throws Exception {
        givenResponse(200, """
                symbol,name,exchange,assetType,ipoDate,delistingDate,status
                AAPL,Apple Inc,NASDAQ,Stock,1980-12-12,null,Active
                BROKEN,row
                MSFT,Microsoft Corporation,NASDAQ,Stock,1986-03-13,null,Active
                """);
        List<StockListItem> expected = List.of(
                new StockListItem("AAPL", "Apple Inc", "NASDAQ", "Stock", "Active"),
                new StockListItem("MSFT", "Microsoft Corporation", "NASDAQ", "Stock", "Active"));
        when(stockListItemRepository.saveAll(expected)).thenReturn(expected);

        assertEquals(expected, service.fetchAllStocks());
        assertEquals("https://www.alphavantage.co/query?function=LISTING_STATUS&apikey=test-key", sentUrl());
    }

    @Test
    void fetchAllStocks_keepsCommasAndQuotesInsideQuotedFields() throws Exception {
        givenResponse(200, """
                symbol,name,exchange,assetType,ipoDate,delistingDate,status
                ACME,"Acme Holdings, Inc.",NYSE,Stock,2001-01-02,null,Active
                NICK,"The ""Best"" Fund, Class A",NYSE ARCA,ETF,2002-03-04,null,Active
                NONE,"",NASDAQ,Stock,2003-05-06,,Active
                PIPE,5" Pipe Co,NYSE,Stock,2004-07-08,null,Active
                """);
        List<StockListItem> expected = List.of(
                new StockListItem("ACME", "Acme Holdings, Inc.", "NYSE", "Stock", "Active"),
                new StockListItem("NICK", "The \"Best\" Fund, Class A", "NYSE ARCA", "ETF", "Active"),
                new StockListItem("NONE", "", "NASDAQ", "Stock", "Active"),
                new StockListItem("PIPE", "5\" Pipe Co", "NYSE", "Stock", "Active"));
        when(stockListItemRepository.saveAll(expected)).thenReturn(expected);

        assertEquals(expected, service.fetchAllStocks());
    }

    @Test
    void fetchAllStocks_keepsARowWithAnUnmatchedQuoteAndCutsAnOverlongName() throws Exception {
        String longName = "n".repeat(300);
        givenResponse(200, "symbol,name,exchange,assetType,ipoDate,delistingDate,status\n"
                + "ODD,\"Odd Co,NYSE,Stock,2001-01-02,null,Active\n"
                + "LONG," + longName + ",NYSE,Stock,2001-01-02,null,Active\n");
        List<StockListItem> expected = List.of(
                new StockListItem("ODD", "\"Odd Co", "NYSE", "Stock", "Active"),
                new StockListItem("LONG", longName.substring(0, 255), "NYSE", "Stock", "Active"));
        when(stockListItemRepository.saveAll(expected)).thenReturn(expected);

        assertEquals(expected, service.fetchAllStocks());
    }

    @Test
    void fetchAllStocks_errorStatus_throwsWithoutLeakingKey() throws Exception {
        givenResponse(503, null);

        IOException exception = assertThrows(IOException.class, () -> service.fetchAllStocks());
        assertEquals("Alpha Vantage request failed with HTTP status 503", exception.getMessage());
        assertFalse(exception.getMessage().contains(TEST_KEY));
        verifyNoInteractions(stockListItemRepository);
    }

    @Test
    void fetchAllStocks_overTheDailyLimit_throwsAndKeepsStoredList() throws Exception {
        givenResponse(200, "{\"Information\": \"rate limit\"}");

        assertThrows(RateLimitException.class, () -> service.fetchAllStocks());
        verifyNoInteractions(stockListItemRepository);
    }

    @Test
    void fetchAllStocks_withoutApiKey_skipsImport() throws Exception {
        for (String missing : new String[]{null, "", "   "}) {
            ExternalStockServiceImpl withoutKey = new ExternalStockServiceImpl(stockListItemRepository, httpClient, missing);

            assertTrue(withoutKey.fetchAllStocks().isEmpty());
        }
        verifyNoInteractions(httpClient, stockListItemRepository);
    }

    @Test
    void getCurrentStockPriceInUSD_parsesGlobalQuote() throws Exception {
        givenResponse(200, "{\"Global Quote\":{\"01. symbol\":\"AAPL\",\"05. price\":\"189.9800\",\"07. latest trading day\":\"2026-03-09\"}}");

        assertEquals(new StockQuote(189.98, LocalDate.of(2026, 3, 9)), service.getCurrentStockPriceInUSD("AAPL"));
        assertEquals("https://www.alphavantage.co/query?function=GLOBAL_QUOTE&symbol=AAPL&apikey=test-key", sentUrl());
    }

    @Test
    void getCurrentStockPriceInUSD_encodesSymbol() throws Exception {
        givenResponse(200, "{\"Global Quote\":{\"05. price\":\"10.0\"}}");

        assertNull(service.getCurrentStockPriceInUSD("BRK.B&x=1").tradingDay(), "the answer has no trading day");

        assertEquals("https://www.alphavantage.co/query?function=GLOBAL_QUOTE&symbol=BRK.B%26x%3D1&apikey=test-key", sentUrl());
    }

    @Test
    void getCurrentStockPriceInUSD_missingQuote_throws() throws Exception {
        givenResponse(200, "{}");

        ExternalApiException exception = assertThrows(ExternalApiException.class,
                () -> service.getCurrentStockPriceInUSD("AAPL"));
        assertEquals("No data found for symbol: AAPL", exception.getMessage());
    }

    @Test
    void getCurrentStockPriceInUSD_withoutApiKey_throwsClearError() {
        ExternalStockServiceImpl withoutKey = new ExternalStockServiceImpl(stockListItemRepository, httpClient, "");

        ExternalApiException exception = assertThrows(ExternalApiException.class,
                () -> withoutKey.getCurrentStockPriceInUSD("AAPL"));
        assertTrue(exception.getMessage().contains("ALPHAVANTAGE_API_KEY"));
        verifyNoInteractions(httpClient);
    }

    @Test
    void springConstructor_createsDefaultHttpClient() {
        assertNotNull(new ExternalStockServiceImpl(stockListItemRepository, TEST_KEY));
    }

    @Test
    void getCurrentStockPriceInUSD_atTheLimit_throwsRateLimit() throws Exception {
        givenResponse(200, "{\"Information\":\"25 requests per day\"}");

        assertThrows(RateLimitException.class, () -> service.getCurrentStockPriceInUSD("AAPL"));
    }

    @Test
    void getCurrentStockPriceInUSD_emptyQuote_throwsNoData() throws Exception {
        givenResponse(200, "{\"Global Quote\":{}}");

        assertThrows(ExternalApiException.class, () -> service.getCurrentStockPriceInUSD("AAPL"));
    }

    @Test
    void getYearEndClose_readsDecemberOfThatYear() throws Exception {
        givenResponse(200, """
                {"Monthly Time Series": {
                  "2026-01-30": {"4. close": "210.0"},
                  "2025-12-31": {"4. close": "160.5"},
                  "2025-11-28": {"4. close": "150.0"}}}""");

        assertEquals(Optional.of(160.5), service.getYearEndClose("AAPL", 2025));
        assertTrue(sentUrl().contains("function=TIME_SERIES_MONTHLY&symbol=AAPL"));
    }

    @Test
    void getYearEndClose_isEmptyForAStockListedLater() throws Exception {
        givenResponse(200, "{\"Monthly Time Series\": {\"2026-01-30\": {\"4. close\": \"10.0\"}}}");

        assertEquals(Optional.empty(), service.getYearEndClose("NEW", 2025));
    }

    @Test
    void isConfiguredOnlyWithAKey() {
        assertTrue(service.isConfigured());
        assertFalse(new ExternalStockServiceImpl(stockListItemRepository, httpClient, " ").isConfigured());
    }
}
