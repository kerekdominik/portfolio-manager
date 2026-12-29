package com.portfolio.dto;

import com.portfolio.entity.enums.AssetCategory;

import java.time.LocalDate;

/**
 * @param price      null while no price is known
 * @param priceDate  the day the price is from
 * @param ytdPercent change since the last close of the previous year, null if that is unknown
 */
public record WatchlistItemResponseDto(Long id, AssetCategory type, String externalId, String name, String symbol,
                                       Double price, LocalDate priceDate, Double ytdPercent) {
}
