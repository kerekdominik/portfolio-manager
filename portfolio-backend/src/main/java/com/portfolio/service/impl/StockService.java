package com.portfolio.service.impl;

import com.portfolio.dto.StockListItemResponseDto;
import com.portfolio.dto.StockRequestDto;
import com.portfolio.dto.StockResponseDto;
import com.portfolio.entity.AssetPrice;
import com.portfolio.entity.Portfolio;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.User;
import com.portfolio.entity.asset.Stock;
import com.portfolio.entity.asset.external.StockListItem;
import com.portfolio.entity.enums.AssetCategory;
import com.portfolio.exception.ExternalApiException;
import com.portfolio.exception.UnknownAssetException;
import com.portfolio.mapper.StockMapper;
import com.portfolio.repository.StockListRepository;
import com.portfolio.repository.StockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class StockService {

    private final StockRepository stockRepository;
    private final StockListRepository stockList;
    private final PortfolioService portfolios;
    private final HoldingService holdings;
    private final AssetPriceService assetPrices;
    private final PortfolioPriceService portfolioPrices;
    private final StockMapper mapper;

    /** What can be added to a portfolio. */
    public List<StockListItemResponseDto> knownStocks() {
        return stockList.findAll().stream().map(mapper::toDto).toList();
    }

    public void add(User user, StockRequestDto request) {
        Portfolio portfolio = portfolios.portfolioOf(user);

        StockListItem listed = stockList.findBySymbol(request.getSymbol())
                .orElseThrow(() -> new UnknownAssetException("Invalid stock symbol"));

        Stock stock = new Stock(
                listed.getSymbol(),
                listed.getName(),
                listed.getExchange()
        );
        saveStock(stock);

        PortfolioAsset holding = mapper.toHolding(request, portfolio, stock, fetchCurrentPrice(request.getSymbol()));
        holdings.add(user, holding, request.getGroupId());
    }

    /** The stocks of the user with the newest known assetPrices. */
    public List<StockResponseDto> holdings(User user) {
        return portfolioPrices.refreshPrices(portfolios.portfolioOf(user)).stream()
                .filter(holding -> holding.getAsset() instanceof Stock)
                .map(mapper::toDto)
                .toList();
    }

    public void saveStock(Stock stock) {
        stockRepository.save(stock);
    }

    public Optional<Stock> getStockById(Long id) {
        return stockRepository.findById(id);
    }

    public List<Stock> getAllStocks() {
        return stockRepository.findAll();
    }

    public void deleteStock(Long id) {
        stockRepository.deleteById(id);
    }

    private double fetchCurrentPrice(String symbol) {
        AssetPrice price = assetPrices.prices(AssetCategory.STOCK, List.of(symbol)).get(symbol);
        if (price == null || price.getPrice() == null) {
            throw new ExternalApiException("No price is available for stock " + symbol);
        }
        return price.getPrice();
    }
}
