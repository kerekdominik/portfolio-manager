package com.portfolio.dto;

import com.portfolio.entity.enums.AssetCategory;

/** @param externalId stock symbol or CoinGecko coin id */
public record WatchlistItemRequestDto(AssetCategory type, String externalId) {
}
