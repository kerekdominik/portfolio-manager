package com.portfolio.controller;

import com.portfolio.dto.StockRequestDto;
import com.portfolio.dto.StockResponseDto;
import com.portfolio.dto.HoldingUpdateDto;
import com.portfolio.dto.QuantityChangeDto;
import com.portfolio.entity.AssetPrice;
import com.portfolio.entity.Group;
import com.portfolio.entity.Portfolio;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.User;
import com.portfolio.entity.asset.Crypto;
import com.portfolio.entity.asset.Stock;
import com.portfolio.entity.asset.external.StockListItem;
import com.portfolio.entity.enums.QuantityChangeReason;
import com.portfolio.exception.ExternalApiException;
import com.portfolio.repository.GroupRepository;
import com.portfolio.repository.PortfolioAssetRepository;
import com.portfolio.repository.PortfolioRepository;
import com.portfolio.repository.StockListRepository;
import com.portfolio.service.impl.AssetPriceService;
import com.portfolio.service.impl.HoldingService;
import com.portfolio.service.impl.PortfolioPriceService;
import com.portfolio.service.impl.StockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.portfolio.entity.enums.AssetCategory.STOCK;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StockControllerTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 1, 15);

    @Mock
    private PortfolioAssetRepository portfolioAssetRepository;
    @Mock
    private GroupRepository groupRepository;
    @Mock
    private StockListRepository stockListRepository;
    @Mock
    private PortfolioRepository portfolioRepository;
    @Mock
    private StockService stockService;
    @Mock
    private AssetPriceService assetPriceService;
    @Mock
    private PortfolioPriceService portfolioPriceService;
    @Mock
    private HoldingService holdingService;

    private StockController controller;
    private User user;
    private Portfolio portfolio;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-01-15T10:00:00Z"), ZoneOffset.UTC);
        controller = new StockController(portfolioAssetRepository, groupRepository, stockListRepository,
                portfolioRepository, stockService, assetPriceService, portfolioPriceService, holdingService,
                clock);

        user = User.builder().id(1L).email("test@example.com").build();
        portfolio = new Portfolio();
        portfolio.setId(10L);
        portfolio.setUser(user);
    }

    private static StockRequestDto request(String symbol, double price, double quantity, LocalDate date, Long groupId) {
        StockRequestDto dto = new StockRequestDto();
        dto.setSymbol(symbol);
        dto.setPrice(price);
        dto.setQuantity(quantity);
        dto.setPurchaseDate(date);
        dto.setGroupId(groupId);
        return dto;
    }

    private void givenListedStock(String symbol) {
        when(portfolioRepository.findByUser(user)).thenReturn(Optional.of(portfolio));
        when(stockListRepository.findBySymbol(symbol))
                .thenReturn(Optional.of(new StockListItem(symbol, "Apple Inc.", "NASDAQ", "Stock", "Active")));
    }

    @Test
    void addStock_savesAssetWithCurrentPriceTodayAndGroup() {
        Group group = new Group("Tech", user);
        givenListedStock("AAPL");
        givenCurrentPrice("AAPL", 190.0);
        when(groupRepository.findByIdAndUser(5L, user)).thenReturn(Optional.of(group));

        ResponseEntity<Map<String, String>> response = controller.addStockToPortfolio(
                request("AAPL", 150.0, 10.0, null, 5L), user);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("Stock added to portfolio successfully", response.getBody().get("message"));

        ArgumentCaptor<PortfolioAsset> saved = ArgumentCaptor.forClass(PortfolioAsset.class);
        verify(portfolioAssetRepository).save(saved.capture());
        PortfolioAsset asset = saved.getValue();
        assertEquals(150.0, asset.getPriceWhenBought());
        assertEquals(10.0, asset.getQuantity());
        assertEquals(TODAY, asset.getPurchaseDate());
        assertEquals(190.0, asset.getCurrentPrice());
        assertEquals(group, asset.getGroup());
        Stock stock = (Stock) asset.getAsset();
        assertEquals("AAPL", stock.getSymbol());
        assertEquals("NASDAQ", stock.getExchange());
        verify(stockService).saveStock(any(Stock.class));
    }

    @Test
    void addStock_keepsGivenPurchaseDateWithoutGroup() {
        LocalDate purchaseDate = LocalDate.of(2025, 6, 1);
        givenListedStock("AAPL");
        givenCurrentPrice("AAPL", 190.0);

        controller.addStockToPortfolio(request("AAPL", 150.0, 1.0, purchaseDate, null), user);

        ArgumentCaptor<PortfolioAsset> saved = ArgumentCaptor.forClass(PortfolioAsset.class);
        verify(portfolioAssetRepository).save(saved.capture());
        assertEquals(purchaseDate, saved.getValue().getPurchaseDate());
        verifyNoInteractions(groupRepository);
    }

    @Test
    void addStock_unknownSymbol_returnsBadRequest() {
        when(portfolioRepository.findByUser(user)).thenReturn(Optional.of(portfolio));
        when(stockListRepository.findBySymbol("XXXX")).thenReturn(Optional.empty());

        ResponseEntity<Map<String, String>> response = controller.addStockToPortfolio(
                request("XXXX", 1.0, 1.0, null, null), user);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("Invalid stock symbol", response.getBody().get("error"));
        verifyNoInteractions(portfolioAssetRepository, stockService);
    }

    @Test
    void addStock_withoutPortfolio_throws() {
        when(portfolioRepository.findByUser(user)).thenReturn(Optional.empty());
        StockRequestDto request = request("AAPL", 1.0, 1.0, null, null);

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> controller.addStockToPortfolio(request, user));
        assertEquals("Portfolio not found for user", exception.getMessage());
    }

    @Test
    void addStock_withoutAPrice_throwsExternalApiException() {
        givenListedStock("AAPL");
        givenCurrentPrice("AAPL", null);
        StockRequestDto request = request("AAPL", 1.0, 1.0, null, null);

        assertThrows(ExternalApiException.class, () -> controller.addStockToPortfolio(request, user));
        verify(portfolioAssetRepository, never()).save(any());
    }

    private void givenCurrentPrice(String symbol, Double value) {
        AssetPrice price = new AssetPrice(STOCK, symbol);
        price.setPrice(value);
        when(assetPriceService.prices(STOCK, List.of(symbol))).thenReturn(Map.of(symbol, price));
    }

    @Test
    void getAllStocks_returnsOnlyStocks() {
        PortfolioAsset apple = new PortfolioAsset(2L, portfolio, new Stock("AAPL", "Apple", "NASDAQ"),
                new Group("Tech", user), 2.0, LocalDate.of(2025, 1, 1), 150.0, 160.0);
        PortfolioAsset bitcoin = new PortfolioAsset(1L, portfolio, new Crypto("bitcoin", "Bitcoin", "btc"),
                null, 1.0, LocalDate.of(2025, 1, 1), 100.0, 120.0);
        when(portfolioRepository.findByUser(user)).thenReturn(Optional.of(portfolio));
        when(portfolioPriceService.refreshPrices(portfolio)).thenReturn(List.of(apple, bitcoin));

        ResponseEntity<List<StockResponseDto>> response = controller.getAllStocksInPortfolio(user);

        assertEquals(1, response.getBody().size());
        StockResponseDto dto = response.getBody().get(0);
        assertEquals("AAPL", dto.getSymbol());
        assertEquals(300.0, dto.getOriginalValue());
        assertEquals(320.0, dto.getCurrentValue());
        assertEquals(20.0, dto.getPnl());
        assertEquals("Tech", dto.getGroupName());
    }

    @Test
    void getAllStocks_withoutGroup_hasNoGroupName() {
        PortfolioAsset apple = new PortfolioAsset(2L, portfolio, new Stock("AAPL", "Apple", "NASDAQ"),
                null, 1.0, LocalDate.of(2025, 1, 1), 150.0, 160.0);
        when(portfolioRepository.findByUser(user)).thenReturn(Optional.of(portfolio));
        when(portfolioPriceService.refreshPrices(portfolio)).thenReturn(List.of(apple));

        StockResponseDto dto = controller.getAllStocksInPortfolio(user).getBody().get(0);

        assertNull(dto.getGroupName());
    }

    @Test
    void addStock_ignoresAnotherUsersGroup() {
        givenListedStock("AAPL");
        givenCurrentPrice("AAPL", 190.0);
        Group foreign = new Group("Theirs", User.builder().id(2L).email("other@example.com").build());
        lenient().when(groupRepository.findById(5L)).thenReturn(Optional.of(foreign));
        lenient().when(groupRepository.findByIdAndUser(5L, user)).thenReturn(Optional.empty());

        controller.addStockToPortfolio(request("AAPL", 150.0, 1.0, null, 5L), user);

        ArgumentCaptor<PortfolioAsset> saved = ArgumentCaptor.forClass(PortfolioAsset.class);
        verify(portfolioAssetRepository).save(saved.capture());
        assertNull(saved.getValue().getGroup());
    }

    @Test
    void updateStock_leavesItToTheHoldingService() {
        HoldingUpdateDto update = new HoldingUpdateDto(175.0, 4.0, TODAY, 7L, null);

        ResponseEntity<Map<String, String>> response = controller.updateStockInPortfolio(1L, update, user);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(holdingService).update(user, 1L, update);
    }

    @Test
    void deleteStock_leavesItToTheHoldingService() {
        QuantityChangeDto change = new QuantityChangeDto(QuantityChangeReason.MISTAKE, 4.0, null, null);

        ResponseEntity<Map<String, String>> response = controller.deleteStockFromPortfolio(1L, change, user);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(holdingService).remove(user, 1L, change);
    }
}
