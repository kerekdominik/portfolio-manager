package com.portfolio.mapper;

import com.portfolio.dto.WatchlistItemResponseDto;
import com.portfolio.entity.AssetPrice;
import com.portfolio.entity.WatchlistItem;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface WatchlistMapper {
    @Mapping(target = "id", source = "item.id")
    @Mapping(target = "type", source = "item.assetCategory")
    @Mapping(target = "externalId", source = "item.externalId")
    @Mapping(target = "name", source = "item.name")
    @Mapping(target = "symbol", source = "item.symbol")
    @Mapping(target = "price", source = "price.price")
    @Mapping(target = "priceDate", source = "price.priceDate")
    @Mapping(target = "ytdPercent", source = "ytdPercent")
    WatchlistItemResponseDto toDto(WatchlistItem item, AssetPrice price, Double ytdPercent);
}
