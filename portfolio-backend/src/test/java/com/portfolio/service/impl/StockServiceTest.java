package com.portfolio.service.impl;

import com.portfolio.dto.StockListItemResponseDto;
import com.portfolio.dto.StockRequestDto;
import com.portfolio.dto.StockResponseDto;
import com.portfolio.entity.AssetPrice;
import com.portfolio.entity.Group;
import com.portfolio.entity.Portfolio;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.User;
import com.portfolio.entity.asset.Crypto;
import com.portfolio.entity.asset.Stock;
import com.portfolio.entity.asset.external.StockListItem;
import com.portfolio.exception.ExternalApiException;
import com.portfolio.exception.UnknownAssetException;
import com.portfolio.mapper.StockMapper;
import com.portfolio.repository.GroupRepository;
import com.portfolio.repository.HoldingSnapshotRepository;
import com.portfolio.repository.ManualSaleRepository;
import com.portfolio.repository.PortfolioAssetRepository;
import com.portfolio.repository.PortfolioRepository;
import com.portfolio.repository.StockListRepository;
import com.portfolio.repository.StockRepository;
import com.portfolio.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

import static com.portfolio.entity.enums.AssetCategory.STOCK;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StockServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 1, 15);

    @Mock
    private StockRepository stockRepository;
    @Mock
    private StockListRepository stockList;
    @Mock
    private PortfolioRepository portfolios;
    @Mock
    private PortfolioAssetRepository portfolioAssets;
    @Mock
    private GroupRepository groups;
    @Mock
    private AssetPriceService assetPrices;
    @Mock
    private PortfolioPriceService portfolioPrices;
    @Mock
    private UserRepository users;
    @Mock
    private ManualSaleRepository sales;
    @Mock
    private HoldingSnapshotRepository savedDays;

    private StockService service;

    private User user;
    private Portfolio portfolio;

    @BeforeEach
    void setUp() {
        HoldingService holdings = new HoldingService(users, portfolioAssets, groups, sales, savedDays,
                Clock.fixed(Instant.parse("2026-01-15T10:00:00Z"), ZoneOffset.UTC));
        service = new StockService(stockRepository, stockList, new PortfolioService(portfolios), holdings, assetPrices,
                portfolioPrices, Mappers.getMapper(StockMapper.class));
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
        when(portfolios.findByUser(user)).thenReturn(Optional.of(portfolio));
        when(stockList.findBySymbol(symbol))
                .thenReturn(Optional.of(new StockListItem(symbol, "Apple Inc.", "NASDAQ", "Stock", "Active")));
    }

    @Test
    void addStock_savesAssetWithCurrentPriceTodayAndGroup() {
        Group group = new Group("Tech", user);
        givenListedStock("AAPL");
        givenCurrentPrice("AAPL", 190.0);
        when(groups.findByIdAndUser(5L, user)).thenReturn(Optional.of(group));

        service.add(user, request("AAPL", 150.0, 10.0, null, 5L));


        ArgumentCaptor<PortfolioAsset> saved = ArgumentCaptor.forClass(PortfolioAsset.class);
        verify(portfolioAssets).save(saved.capture());
        PortfolioAsset asset = saved.getValue();
        assertEquals(150.0, asset.getPriceWhenBought());
        assertEquals(10.0, asset.getQuantity());
        assertEquals(TODAY, asset.getPurchaseDate());
        assertEquals(190.0, asset.getCurrentPrice());
        assertEquals(group, asset.getGroup());
        Stock stock = (Stock) asset.getAsset();
        assertEquals("AAPL", stock.getSymbol());
        assertEquals("NASDAQ", stock.getExchange());
        verify(stockRepository).save(any(Stock.class));
    }

    @Test
    void addStock_keepsGivenPurchaseDateWithoutGroup() {
        LocalDate purchaseDate = LocalDate.of(2025, 6, 1);
        givenListedStock("AAPL");
        givenCurrentPrice("AAPL", 190.0);

        service.add(user, request("AAPL", 150.0, 1.0, purchaseDate, null));

        ArgumentCaptor<PortfolioAsset> saved = ArgumentCaptor.forClass(PortfolioAsset.class);
        verify(portfolioAssets).save(saved.capture());
        assertEquals(purchaseDate, saved.getValue().getPurchaseDate());
        verifyNoInteractions(groups);
    }

    @Test
    void addStock_unknownSymbol_isRefused() {
        when(portfolios.findByUser(user)).thenReturn(Optional.of(portfolio));
        when(stockList.findBySymbol("XXXX")).thenReturn(Optional.empty());

        StockRequestDto request = request("XXXX", 1.0, 1.0, null, null);

        UnknownAssetException exception = assertThrows(UnknownAssetException.class, () -> service.add(user, request));
        assertEquals("Invalid stock symbol", exception.getMessage());
        verifyNoInteractions(portfolioAssets, stockRepository);
    }

    @Test
    void addStock_withoutPortfolio_throws() {
        when(portfolios.findByUser(user)).thenReturn(Optional.empty());
        StockRequestDto request = request("AAPL", 1.0, 1.0, null, null);

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> service.add(user, request));
        assertEquals("Portfolio not found for user", exception.getMessage());
    }

    @Test
    void addStock_withoutAPrice_throwsExternalApiException() {
        givenListedStock("AAPL");
        givenCurrentPrice("AAPL", null);
        StockRequestDto request = request("AAPL", 1.0, 1.0, null, null);

        assertThrows(ExternalApiException.class, () -> service.add(user, request));
        verify(portfolioAssets, never()).save(any());
    }

    private void givenCurrentPrice(String symbol, Double value) {
        AssetPrice price = new AssetPrice(STOCK, symbol);
        price.setPrice(value);
        when(assetPrices.prices(STOCK, List.of(symbol))).thenReturn(Map.of(symbol, price));
    }

    @Test
    void getAllStocks_returnsOnlyStocks() {
        PortfolioAsset apple = new PortfolioAsset(2L, portfolio, new Stock("AAPL", "Apple", "NASDAQ"),
                new Group("Tech", user), 2.0, LocalDate.of(2025, 1, 1), 150.0, 160.0, false);
        PortfolioAsset bitcoin = new PortfolioAsset(1L, portfolio, new Crypto("bitcoin", "Bitcoin", "btc"),
                null, 1.0, LocalDate.of(2025, 1, 1), 100.0, 120.0, false);
        when(portfolios.findByUser(user)).thenReturn(Optional.of(portfolio));
        when(portfolioPrices.refreshPrices(portfolio)).thenReturn(List.of(apple, bitcoin));

        List<StockResponseDto> response = service.holdings(user);

        assertEquals(1, response.size());
        StockResponseDto dto = response.get(0);
        assertEquals("AAPL", dto.getSymbol());
        assertEquals(300.0, dto.getOriginalValue());
        assertEquals(320.0, dto.getCurrentValue());
        assertEquals(20.0, dto.getPnl());
        assertEquals("Tech", dto.getGroupName());
    }

    @Test
    void getAllStocks_withoutGroup_hasNoGroupName() {
        PortfolioAsset apple = new PortfolioAsset(2L, portfolio, new Stock("AAPL", "Apple", "NASDAQ"),
                null, 1.0, LocalDate.of(2025, 1, 1), 150.0, 160.0, false);
        when(portfolios.findByUser(user)).thenReturn(Optional.of(portfolio));
        when(portfolioPrices.refreshPrices(portfolio)).thenReturn(List.of(apple));

        StockResponseDto dto = service.holdings(user).get(0);

        assertNull(dto.getGroupName());
    }

    @Test
    void addStock_ignoresAnotherUsersGroup() {
        givenListedStock("AAPL");
        givenCurrentPrice("AAPL", 190.0);
        Group foreign = new Group("Theirs", User.builder().id(2L).email("other@example.com").build());
        lenient().when(groups.findById(5L)).thenReturn(Optional.of(foreign));
        lenient().when(groups.findByIdAndUser(5L, user)).thenReturn(Optional.empty());

        service.add(user, request("AAPL", 150.0, 1.0, null, 5L));

        ArgumentCaptor<PortfolioAsset> saved = ArgumentCaptor.forClass(PortfolioAsset.class);
        verify(portfolioAssets).save(saved.capture());
        assertNull(saved.getValue().getGroup());
    }

    @Test
    void knownStocks_mapsListItems() {
        when(stockList.findAll())
                .thenReturn(List.of(new StockListItem("AAPL", "Apple Inc.", "NASDAQ", "Stock", "Active")));

        assertEquals(List.of(new StockListItemResponseDto("AAPL", "Apple Inc.", "NASDAQ", "Stock", "Active")), service.knownStocks());
    }

    @Test
    void testSaveStock() {
        // Arrange
        Stock stock = new Stock("AAPL", "Apple Inc.", "NASDAQ");

        // Act
        service.saveStock(stock);

        // Assert
        verify(stockRepository, times(1)).save(stock);
    }

    @Test
    void testGetStockById_Found() {
        // Arrange
        Long stockId = 1L;
        Stock stock = new Stock("AAPL", "Apple Inc.", "NASDAQ");
        stock.setId(stockId);
        when(stockRepository.findById(stockId)).thenReturn(Optional.of(stock));

        // Act
        Optional<Stock> result = service.getStockById(stockId);

        // Assert
        assertTrue(result.isPresent());
        assertEquals(stock, result.get());
        verify(stockRepository, times(1)).findById(stockId);
    }

    @Test
    void testGetStockById_NotFound() {
        // Arrange
        Long stockId = 1L;
        when(stockRepository.findById(stockId)).thenReturn(Optional.empty());

        // Act
        Optional<Stock> result = service.getStockById(stockId);

        // Assert
        assertFalse(result.isPresent());
        verify(stockRepository, times(1)).findById(stockId);
    }

    @Test
    void testGetAllStocks() {
        // Arrange
        Stock stock1 = new Stock("AAPL", "Apple Inc.", "NASDAQ");
        Stock stock2 = new Stock("GOOGL", "Alphabet Inc.", "NASDAQ");
        List<Stock> stocks = Arrays.asList(stock1, stock2);
        when(stockRepository.findAll()).thenReturn(stocks);

        // Act
        List<Stock> result = service.getAllStocks();

        // Assert
        assertNotNull(result);
        assertEquals(2, result.size());
        assertEquals(stocks, result);
        verify(stockRepository, times(1)).findAll();
    }

    @Test
    void testDeleteStock() {
        // Arrange
        Long stockId = 1L;

        // Act
        service.deleteStock(stockId);

        // Assert
        verify(stockRepository, times(1)).deleteById(stockId);
    }
}
