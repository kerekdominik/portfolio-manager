package com.portfolio.dto;

/** A stock that can be added to a portfolio. */
public record StockListItemResponseDto(String symbol, String name, String exchange, String assetType, String status) {
}
