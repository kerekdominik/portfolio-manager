package com.portfolio.mapper;

import com.portfolio.dto.CryptoListItemResponseDto;
import com.portfolio.dto.CryptoRequestDto;
import com.portfolio.dto.CryptoResponseDto;
import com.portfolio.entity.Portfolio;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.asset.Crypto;
import com.portfolio.entity.asset.external.CryptoListItem;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface CryptoMapper {

    CryptoListItemResponseDto toDto(CryptoListItem listed);

    @Mapping(target = "id", source = "holding.id")
    @Mapping(target = "coinId", source = "coin.externalId")
    @Mapping(target = "name", source = "coin.name")
    @Mapping(target = "symbol", source = "coin.symbol")
    @Mapping(target = "price", source = "holding.priceWhenBought")
    @Mapping(target = "groupName", source = "holding.group.name")
    CryptoResponseDto toDto(PortfolioAsset holding, Crypto coin);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "portfolio", source = "portfolio")
    @Mapping(target = "asset", source = "coin")
    @Mapping(target = "group", ignore = true) // only one of the user's own, see HoldingService
    @Mapping(target = "priceWhenBought", source = "request.price")
    @Mapping(target = "currentPrice", source = "currentPrice")
    PortfolioAsset toHolding(CryptoRequestDto request, Portfolio portfolio, Crypto coin, double currentPrice);
}
