package com.portfolio.controller;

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
import com.portfolio.repository.GroupRepository;
import com.portfolio.repository.PortfolioAssetRepository;
import com.portfolio.repository.PortfolioRepository;
import com.portfolio.repository.StockListRepository;
import com.portfolio.service.impl.AssetPriceService;
import com.portfolio.service.impl.PortfolioPriceService;
import com.portfolio.service.impl.StockService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/stock")
@RequiredArgsConstructor
@Tag(name = "StockController", description = "API for managing stocks in portfolios")
public class StockController {

    private static final String PORTFOLIO_NOT_FOUND = "Portfolio not found for user";
    private static final String ERROR = "error";
    private static final String MESSAGE = "message";
    private static final String STOCK_NOT_FOUND = "Stock asset not found";

    private final PortfolioAssetRepository portfolioAssetRepository;
    private final GroupRepository groupRepository;
    private final StockListRepository stockListRepository;
    private final PortfolioRepository portfolioRepository;
    private final StockService stockService;
    private final AssetPriceService assetPriceService;
    private final PortfolioPriceService portfolioPriceService;
    private final Clock clock;

    @PostMapping
    @Operation(summary = "Add stock to portfolio", description = "Adds a new stock to the user's portfolio.")
    public ResponseEntity<Map<String, String>> addStockToPortfolio(
            @Valid @RequestBody StockRequestDto stockRequest,
            @AuthenticationPrincipal User user) {

        Portfolio portfolio = portfolioRepository.findByUser(user)
                .orElseThrow(() -> new NotFoundException(PORTFOLIO_NOT_FOUND));

        Optional<StockListItem> stockListItemOpt = stockListRepository.findBySymbol(stockRequest.getSymbol());
        if (stockListItemOpt.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of(ERROR, "Invalid stock symbol"));
        }

        Stock stock = new Stock(
                stockListItemOpt.get().getSymbol(),
                stockListItemOpt.get().getName(),
                stockListItemOpt.get().getExchange()
        );
        stockService.saveStock(stock);

        PortfolioAsset portfolioAsset = new PortfolioAsset();
        portfolioAsset.setPortfolio(portfolio);
        portfolioAsset.setAsset(stock);
        portfolioAsset.setPriceWhenBought(stockRequest.getPrice());
        portfolioAsset.setQuantity(stockRequest.getQuantity());
        portfolioAsset.setPurchaseDate(
                stockRequest.getPurchaseDate() != null ? stockRequest.getPurchaseDate() : LocalDate.now(clock)
        );

        portfolioAsset.setCurrentPrice(fetchCurrentPrice(stockRequest.getSymbol()));

        if (stockRequest.getGroupId() != null) {
            groupRepository.findByIdAndUser(stockRequest.getGroupId(), user).ifPresent(portfolioAsset::setGroup);
        }

        portfolioAssetRepository.save(portfolioAsset);
        return ResponseEntity.ok(Map.of(MESSAGE, "Stock added to portfolio successfully"));
    }

    @GetMapping
    @Operation(summary = "Get all stocks in portfolio", description = "Retrieves all stocks in the user's portfolio.")
    public ResponseEntity<List<StockResponseDto>> getAllStocksInPortfolio(
            @AuthenticationPrincipal User user) {

        Portfolio portfolio = portfolioRepository.findByUser(user)
                .orElseThrow(() -> new NotFoundException(PORTFOLIO_NOT_FOUND));

        List<StockResponseDto> stocks = portfolioPriceService.refreshPrices(portfolio).stream()
                .filter(asset -> asset.getAsset() instanceof Stock)
                .map(this::getStockResponseDto)
                .toList();

        return ResponseEntity.ok(stocks);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update stock in portfolio", description = "Updates the details of a stock in the user's portfolio.")
    public ResponseEntity<Map<String, String>> updateStockInPortfolio(
            @PathVariable Long id,
            @Valid @RequestBody StockRequestDto stockRequest,
            @AuthenticationPrincipal User user) {

        Portfolio portfolio = portfolioRepository.findByUser(user)
                .orElseThrow(() -> new NotFoundException(PORTFOLIO_NOT_FOUND));

        Optional<PortfolioAsset> portfolioAssetOpt = portfolioAssetRepository.findByIdAndPortfolio(id, portfolio);
        if (portfolioAssetOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(ERROR, STOCK_NOT_FOUND));
        }

        PortfolioAsset portfolioAsset = portfolioAssetOpt.get();
        portfolioAsset.setPriceWhenBought(stockRequest.getPrice());
        portfolioAsset.setQuantity(stockRequest.getQuantity());
        portfolioAsset.setPurchaseDate(
                stockRequest.getPurchaseDate() != null ? stockRequest.getPurchaseDate() : LocalDate.now(clock)
        );

        if (stockRequest.getGroupId() != null) {
            groupRepository.findByIdAndUser(stockRequest.getGroupId(), user).ifPresent(portfolioAsset::setGroup);
        } else {
            portfolioAsset.setGroup(null);
        }

        portfolioAssetRepository.save(portfolioAsset);
        return ResponseEntity.ok(Map.of(MESSAGE, "Stock updated successfully"));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete stock from portfolio", description = "Removes a stock from the user's portfolio.")
    public ResponseEntity<Map<String, String>> deleteStockFromPortfolio(
            @PathVariable Long id,
            @AuthenticationPrincipal User user) {

        Portfolio portfolio = portfolioRepository.findByUser(user)
                .orElseThrow(() -> new NotFoundException(PORTFOLIO_NOT_FOUND));

        Optional<PortfolioAsset> portfolioAssetOpt = portfolioAssetRepository.findByIdAndPortfolio(id, portfolio);
        if (portfolioAssetOpt.isPresent()) {
            portfolioAssetRepository.delete(portfolioAssetOpt.get());
            return ResponseEntity.ok(Map.of(MESSAGE, "Stock deleted successfully"));
        }

        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(ERROR, STOCK_NOT_FOUND));
    }

    private double fetchCurrentPrice(String symbol) {
        AssetPrice price = assetPriceService.prices(AssetCategory.STOCK, List.of(symbol)).get(symbol);
        if (price == null || price.getPrice() == null) {
            throw new ExternalApiException("No price is available for stock " + symbol);
        }
        return price.getPrice();
    }

    private StockResponseDto getStockResponseDto(PortfolioAsset stock) {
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
