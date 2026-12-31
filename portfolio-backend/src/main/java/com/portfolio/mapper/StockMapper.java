package com.portfolio.mapper;

import com.portfolio.dto.StockListItemResponseDto;
import com.portfolio.dto.StockRequestDto;
import com.portfolio.dto.StockResponseDto;
import com.portfolio.entity.Portfolio;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.asset.Stock;
import com.portfolio.entity.asset.external.StockListItem;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface StockMapper {

    StockListItemResponseDto toDto(StockListItem listed);

    @Mapping(target = "name", source = "asset.name")
    @Mapping(target = "symbol", source = "asset.symbol")
    @Mapping(target = "exchange", ignore = true) // not filled so far, so the API answers null
    @Mapping(target = "price", source = "priceWhenBought")
    @Mapping(target = "groupName", source = "group.name")
    StockResponseDto toDto(PortfolioAsset holding);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "portfolio", source = "portfolio")
    @Mapping(target = "asset", source = "stock")
    @Mapping(target = "group", ignore = true) // only one of the user's own, see HoldingService
    @Mapping(target = "priceWhenBought", source = "request.price")
    @Mapping(target = "currentPrice", source = "currentPrice")
    PortfolioAsset toHolding(StockRequestDto request, Portfolio portfolio, Stock stock, double currentPrice);
}
