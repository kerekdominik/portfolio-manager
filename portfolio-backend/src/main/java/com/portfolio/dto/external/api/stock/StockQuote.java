package com.portfolio.dto.external.api.stock;

import java.time.LocalDate;

/**
 * @param price      in US dollars
 * @param tradingDay the day the price is from, null if the provider does not tell
 */
public record StockQuote(double price, LocalDate tradingDay) {
}
