package com.portfolio.service;

import com.portfolio.dto.external.api.stock.StockQuote;
import com.portfolio.entity.asset.external.StockListItem;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

public interface ExternalStockService {
    List<StockListItem> fetchAllStocks() throws IOException, InterruptedException;
    StockQuote getCurrentStockPriceInUSD(String symbol) throws IOException, InterruptedException;

    /** Whether an API key is set; without one no price can be fetched. */
    boolean isConfigured();

    /** @return the last close of the given year, empty if the stock was not traded then */
    Optional<Double> getYearEndClose(String symbol, int year) throws IOException, InterruptedException;
}
