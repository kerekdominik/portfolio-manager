package com.portfolio.service.impl;

import com.portfolio.dto.CryptoListItemResponseDto;
import com.portfolio.dto.CryptoRequestDto;
import com.portfolio.dto.CryptoResponseDto;
import com.portfolio.dto.external.api.crypto.CurrentCryptoResponse;
import com.portfolio.entity.Group;
import com.portfolio.entity.Portfolio;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.User;
import com.portfolio.entity.asset.Crypto;
import com.portfolio.entity.asset.Stock;
import com.portfolio.entity.asset.external.CryptoListItem;
import com.portfolio.exception.ExternalApiException;
import com.portfolio.exception.UnknownAssetException;
import com.portfolio.mapper.CryptoMapper;
import com.portfolio.repository.CryptoListRepository;
import com.portfolio.repository.CryptoRepository;
import com.portfolio.repository.GroupRepository;
import com.portfolio.repository.HoldingSnapshotRepository;
import com.portfolio.repository.ManualSaleRepository;
import com.portfolio.repository.PortfolioAssetRepository;
import com.portfolio.repository.PortfolioRepository;
import com.portfolio.repository.UserRepository;
import com.portfolio.service.ExternalCryptoService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CryptoServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 1, 15);

    @Mock
    private CryptoRepository cryptoRepository;
    @Mock
    private CryptoListRepository cryptoList;
    @Mock
    private PortfolioRepository portfolios;
    @Mock
    private PortfolioAssetRepository portfolioAssets;
    @Mock
    private GroupRepository groups;
    @Mock
    private ExternalCryptoService externalCryptos;
    @Mock
    private PortfolioPriceService portfolioPrices;
    @Mock
    private UserRepository users;
    @Mock
    private ManualSaleRepository sales;
    @Mock
    private HoldingSnapshotRepository savedDays;

    private CryptoService service;

    private User user;
    private Portfolio portfolio;

    @BeforeEach
    void setUp() {
        HoldingService holdings = new HoldingService(users, portfolioAssets, groups, sales, savedDays,
                Clock.fixed(Instant.parse("2026-01-15T10:00:00Z"), ZoneOffset.UTC));
        service = new CryptoService(cryptoRepository, cryptoList, new PortfolioService(portfolios), holdings, externalCryptos,
                portfolioPrices, Mappers.getMapper(CryptoMapper.class));
        user = User.builder().id(1L).email("test@example.com").build();
        portfolio = new Portfolio();
        portfolio.setId(10L);
        portfolio.setUser(user);
    }

    @AfterEach
    void clearInterruptFlag() {
        Thread.interrupted();
    }

    private static CurrentCryptoResponse priceResponse(String id, double usd) {
        return new CurrentCryptoResponse(Map.of(id, Map.of("usd", usd)));
    }

    @Test
    void addCrypto_savesAssetWithCurrentPriceTodayAndGroup() throws Exception {
        Group group = new Group("Long term", user);
        when(portfolios.findByUser(user)).thenReturn(Optional.of(portfolio));
        when(cryptoList.findById("bitcoin")).thenReturn(Optional.of(new CryptoListItem("bitcoin", "btc", "Bitcoin")));
        when(externalCryptos.getCryptoPriceInUsd("bitcoin")).thenReturn(priceResponse("bitcoin", 50000.0));
        when(groups.findByIdAndUser(5L, user)).thenReturn(Optional.of(group));

        service.add(user, new CryptoRequestDto("bitcoin", 40000.0, 0.5, null, 5L));


        ArgumentCaptor<PortfolioAsset> saved = ArgumentCaptor.forClass(PortfolioAsset.class);
        verify(portfolioAssets).save(saved.capture());
        PortfolioAsset asset = saved.getValue();
        assertEquals(portfolio, asset.getPortfolio());
        assertEquals(40000.0, asset.getPriceWhenBought());
        assertEquals(0.5, asset.getQuantity());
        assertEquals(TODAY, asset.getPurchaseDate());
        assertEquals(50000.0, asset.getCurrentPrice());
        assertEquals(group, asset.getGroup());
        assertEquals("bitcoin", ((Crypto) asset.getAsset()).getExternalId());
        verify(cryptoRepository).save(any(Crypto.class));
    }

    @Test
    void addCrypto_keepsGivenPurchaseDateAndSkipsGroupWhenNoneGiven() throws Exception {
        LocalDate purchaseDate = LocalDate.of(2025, 6, 1);
        when(portfolios.findByUser(user)).thenReturn(Optional.of(portfolio));
        when(cryptoList.findById("ethereum")).thenReturn(Optional.of(new CryptoListItem("ethereum", "eth", "Ethereum")));
        when(externalCryptos.getCryptoPriceInUsd("ethereum")).thenReturn(priceResponse("ethereum", 3000.0));

        service.add(user, new CryptoRequestDto("ethereum", 2500.0, 1.0, purchaseDate, null));

        ArgumentCaptor<PortfolioAsset> saved = ArgumentCaptor.forClass(PortfolioAsset.class);
        verify(portfolioAssets).save(saved.capture());
        assertEquals(purchaseDate, saved.getValue().getPurchaseDate());
        assertNull(saved.getValue().getGroup());
        verifyNoInteractions(groups);
    }

    @Test
    void addCrypto_unknownId_isRefused() {
        when(portfolios.findByUser(user)).thenReturn(Optional.of(portfolio));
        when(cryptoList.findById("unknown")).thenReturn(Optional.empty());

        CryptoRequestDto request = new CryptoRequestDto("unknown", 1.0, 1.0, null, null);

        UnknownAssetException exception = assertThrows(UnknownAssetException.class, () -> service.add(user, request));
        assertEquals("Invalid asset ID", exception.getMessage());
        verifyNoInteractions(portfolioAssets, cryptoRepository);
    }

    @Test
    void addCrypto_withoutPortfolio_throws() {
        when(portfolios.findByUser(user)).thenReturn(Optional.empty());
        CryptoRequestDto request = new CryptoRequestDto("bitcoin", 1.0, 1.0, null, null);

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> service.add(user, request));
        assertEquals("Portfolio not found for user", exception.getMessage());
    }

    @Test
    void addCrypto_priceLookupFails_throwsExternalApiException() throws Exception {
        when(portfolios.findByUser(user)).thenReturn(Optional.of(portfolio));
        when(cryptoList.findById("bitcoin")).thenReturn(Optional.of(new CryptoListItem("bitcoin", "btc", "Bitcoin")));
        when(externalCryptos.getCryptoPriceInUsd("bitcoin")).thenThrow(new IOException("CoinGecko down"));
        CryptoRequestDto request = new CryptoRequestDto("bitcoin", 1.0, 1.0, null, null);

        ExternalApiException exception = assertThrows(ExternalApiException.class,
                () -> service.add(user, request));
        assertInstanceOf(IOException.class, exception.getCause());
        verify(portfolioAssets, never()).save(any());
    }

    @Test
    void addCrypto_priceLookupInterrupted_keepsInterruptFlag() throws Exception {
        when(portfolios.findByUser(user)).thenReturn(Optional.of(portfolio));
        when(cryptoList.findById("bitcoin")).thenReturn(Optional.of(new CryptoListItem("bitcoin", "btc", "Bitcoin")));
        when(externalCryptos.getCryptoPriceInUsd("bitcoin")).thenThrow(new InterruptedException());
        CryptoRequestDto request = new CryptoRequestDto("bitcoin", 1.0, 1.0, null, null);

        assertThrows(ExternalApiException.class, () -> service.add(user, request));
        assertTrue(Thread.currentThread().isInterrupted());
    }

    @Test
    void getAllCryptos_returnsOnlyCryptosWithFreshPrices() {
        PortfolioAsset bitcoin = new PortfolioAsset(1L, portfolio, new Crypto("bitcoin", "Bitcoin", "btc"),
                new Group("Long term", user), 2.0, LocalDate.of(2025, 1, 1), 100.0, 0.0);
        PortfolioAsset apple = new PortfolioAsset(2L, portfolio, new Stock("AAPL", "Apple", "NASDAQ"),
                null, 1.0, LocalDate.of(2025, 1, 1), 150.0, 160.0);
        bitcoin.setCurrentPrice(150.0);
        when(portfolios.findByUser(user)).thenReturn(Optional.of(portfolio));
        when(portfolioPrices.refreshPrices(portfolio)).thenReturn(List.of(bitcoin, apple));

        List<CryptoResponseDto> response = service.holdings(user);

        assertEquals(1, response.size());
        CryptoResponseDto dto = response.get(0);
        assertEquals(1L, dto.getId());
        assertEquals("Bitcoin", dto.getName());
        assertEquals("btc", dto.getSymbol());
        assertEquals("bitcoin", dto.getCoinId());
        assertEquals(200.0, dto.getOriginalValue());
        assertEquals(150.0, dto.getCurrentPrice());
        assertEquals(300.0, dto.getCurrentValue());
        assertEquals(100.0, dto.getPnl());
        assertEquals("Long term", dto.getGroupName());
    }

    @Test
    void addCrypto_ignoresAnotherUsersGroup() throws Exception {
        when(portfolios.findByUser(user)).thenReturn(Optional.of(portfolio));
        when(cryptoList.findById("bitcoin")).thenReturn(Optional.of(new CryptoListItem("bitcoin", "btc", "Bitcoin")));
        when(externalCryptos.getCryptoPriceInUsd("bitcoin")).thenReturn(priceResponse("bitcoin", 50000.0));
        Group foreign = new Group("Theirs", User.builder().id(2L).email("other@example.com").build());
        lenient().when(groups.findById(5L)).thenReturn(Optional.of(foreign));
        lenient().when(groups.findByIdAndUser(5L, user)).thenReturn(Optional.empty());

        service.add(user, new CryptoRequestDto("bitcoin", 1.0, 1.0, null, 5L));

        ArgumentCaptor<PortfolioAsset> saved = ArgumentCaptor.forClass(PortfolioAsset.class);
        verify(portfolioAssets).save(saved.capture());
        assertNull(saved.getValue().getGroup());
    }

    @Test
    void knownCryptos_mapsListItems() {
        when(cryptoList.findAll()).thenReturn(List.of(new CryptoListItem("bitcoin", "btc", "Bitcoin")));

        CryptoListItemResponseDto bitcoin = new CryptoListItemResponseDto();
        bitcoin.setId("bitcoin");
        bitcoin.setSymbol("btc");
        bitcoin.setName("Bitcoin");
        assertEquals(List.of(bitcoin), service.knownCryptos());
    }

    @Test
    void testSaveCrypto() {
        // Arrange
        Crypto crypto = new Crypto();
        crypto.setId(1L);
        crypto.setExternalId("crypto-123");

        // Act
        service.saveCrypto(crypto);

        // Assert
        verify(cryptoRepository).save(crypto);
    }

    @Test
    void testGetCryptoById_Found() {
        // Arrange
        Long id = 1L;
        Crypto crypto = new Crypto();
        crypto.setId(id);
        when(cryptoRepository.findById(id)).thenReturn(Optional.of(crypto));

        // Act
        Optional<Crypto> result = service.getCryptoById(id);

        // Assert
        assertTrue(result.isPresent());
        assertEquals(crypto, result.get());
        verify(cryptoRepository).findById(id);
    }

    @Test
    void testGetCryptoById_NotFound() {
        // Arrange
        Long id = 1L;
        when(cryptoRepository.findById(id)).thenReturn(Optional.empty());

        // Act
        Optional<Crypto> result = service.getCryptoById(id);

        // Assert
        assertFalse(result.isPresent());
        verify(cryptoRepository).findById(id);
    }

    @Test
    void testGetCryptoByExternalId_Found() {
        // Arrange
        String externalId = "crypto-123";
        Crypto crypto = new Crypto();
        crypto.setExternalId(externalId);
        when(cryptoRepository.findByExternalId(externalId)).thenReturn(Optional.of(crypto));

        // Act
        Optional<Crypto> result = service.getCryptoByExternalId(externalId);

        // Assert
        assertTrue(result.isPresent());
        assertEquals(crypto, result.get());
        verify(cryptoRepository).findByExternalId(externalId);
    }

    @Test
    void testGetCryptoByExternalId_NotFound() {
        // Arrange
        String externalId = "crypto-123";
        when(cryptoRepository.findByExternalId(externalId)).thenReturn(Optional.empty());

        // Act
        Optional<Crypto> result = service.getCryptoByExternalId(externalId);

        // Assert
        assertFalse(result.isPresent());
        verify(cryptoRepository).findByExternalId(externalId);
    }

    @Test
    void testGetCryptosByUserId() {
        // Arrange
        Long userId = 1L;
        List<Crypto> cryptos = Arrays.asList(new Crypto(), new Crypto());
        when(cryptoRepository.findAllById(userId)).thenReturn(cryptos);

        // Act
        List<Crypto> result = service.getCryptosByUserId(userId);

        // Assert
        assertNotNull(result);
        assertEquals(cryptos.size(), result.size());
        verify(cryptoRepository).findAllById(userId);
    }

    @Test
    void testDeleteCrypto() {
        // Arrange
        Long id = 1L;

        // Act
        service.deleteCrypto(id);

        // Assert
        verify(cryptoRepository).deleteById(id);
    }

    @Test
    void testDeleteCrypto_VerifyNoMoreInteractions() {
        // Arrange
        Long id = 1L;

        // Act
        service.deleteCrypto(id);

        // Assert
        verify(cryptoRepository).deleteById(id);
        verifyNoMoreInteractions(cryptoRepository);
    }
}
