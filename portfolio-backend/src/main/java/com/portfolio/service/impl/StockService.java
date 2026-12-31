package com.portfolio.service.impl;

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
import com.portfolio.exception.NotFoundException;
import com.portfolio.exception.UnknownAssetException;
import com.portfolio.repository.GroupRepository;
import com.portfolio.repository.PortfolioAssetRepository;
import com.portfolio.repository.PortfolioRepository;
import com.portfolio.repository.StockListRepository;
import com.portfolio.repository.StockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class StockService {

    private final StockRepository stockRepository;
    private final StockListRepository stockList;
    private final PortfolioRepository portfolios;
    private final PortfolioAssetRepository portfolioAssets;
    private final GroupRepository groups;
    private final AssetPriceService assetPrices;
    private final PortfolioPriceService portfolioPrices;
    private final Clock clock;

    /** What can be added to a portfolio. */
    public List<Map<String, String>> knownStocks() {
        return stockList.findAll()
                .stream()
                .map(stock -> {
                    Map<String, String> details = new HashMap<>();
                    details.put("symbol", stock.getSymbol());
                    details.put("name", stock.getName());
                    details.put("exchange", stock.getExchange());
                    details.put("assetType", stock.getAssetType());
                    details.put("status", stock.getStatus());
                    return details;
                })
                .toList();
    }

    public void add(User user, StockRequestDto request) {
        Portfolio portfolio = portfolioOf(user);

        StockListItem listed = stockList.findBySymbol(request.getSymbol())
                .orElseThrow(() -> new UnknownAssetException("Invalid stock symbol"));

        Stock stock = new Stock(
                listed.getSymbol(),
                listed.getName(),
                listed.getExchange()
        );
        saveStock(stock);

        PortfolioAsset portfolioAsset = new PortfolioAsset();
        portfolioAsset.setPortfolio(portfolio);
        portfolioAsset.setAsset(stock);
        portfolioAsset.setPriceWhenBought(request.getPrice());
        portfolioAsset.setQuantity(request.getQuantity());
        portfolioAsset.setPurchaseDate(
                request.getPurchaseDate() != null ? request.getPurchaseDate() : LocalDate.now(clock)
        );

        portfolioAsset.setCurrentPrice(fetchCurrentPrice(request.getSymbol()));

        if (request.getGroupId() != null) {
            groups.findByIdAndUser(request.getGroupId(), user).ifPresent(portfolioAsset::setGroup);
        }

        portfolioAssets.save(portfolioAsset);
    }

    /** The stocks of the user with the newest known assetPrices. */
    public List<StockResponseDto> holdings(User user) {
        return portfolioPrices.refreshPrices(portfolioOf(user)).stream()
                .filter(asset -> asset.getAsset() instanceof Stock)
                .map(StockService::toDto)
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

    private Portfolio portfolioOf(User user) {
        return portfolios.findByUser(user).orElseThrow(() -> new NotFoundException("Portfolio not found for user"));
    }

    private double fetchCurrentPrice(String symbol) {
        AssetPrice price = assetPrices.prices(AssetCategory.STOCK, List.of(symbol)).get(symbol);
        if (price == null || price.getPrice() == null) {
            throw new ExternalApiException("No price is available for stock " + symbol);
        }
        return price.getPrice();
    }

    private static StockResponseDto toDto(PortfolioAsset stock) {
        StockResponseDto dto = new StockResponseDto();
        dto.setId(stock.getId());
        dto.setName(stock.getAsset().getName());
        dto.setSymbol(stock.getAsset().getSymbol());
        dto.setQuantity(stock.getQuantity());
        dto.setPrice(stock.getPriceWhenBought());
        dto.setOriginalValue(stock.getPriceWhenBought() * stock.getQuantity());
        dto.setCurrentPrice(stock.getCurrentPrice());
        dto.setCurrentValue(stock.getCurrentPrice() * stock.getQuantity());
        dto.setPnl((stock.getCurrentPrice() - stock.getPriceWhenBought()) * stock.getQuantity());
        dto.setPurchaseDate(stock.getPurchaseDate());
        dto.setGroupName(stock.getGroup() != null ? stock.getGroup().getName() : null);
        return dto;
    }
}
