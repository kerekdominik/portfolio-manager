package com.portfolio.service.impl;

import com.portfolio.dto.WatchlistItemResponseDto;
import com.portfolio.entity.AssetPrice;
import com.portfolio.entity.User;
import com.portfolio.entity.WatchlistItem;
import com.portfolio.entity.asset.external.CryptoListItem;
import com.portfolio.entity.asset.external.StockListItem;
import com.portfolio.mapper.WatchlistMapperImpl;
import com.portfolio.repository.CryptoListRepository;
import com.portfolio.repository.StockListRepository;
import com.portfolio.repository.WatchlistItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.portfolio.entity.enums.AssetCategory.CRYPTOCURRENCY;
import static com.portfolio.entity.enums.AssetCategory.STOCK;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WatchlistServiceTest {

    @Mock
    private WatchlistItemRepository items;
    @Mock
    private CryptoListRepository cryptoList;
    @Mock
    private StockListRepository stockList;
    @Mock
    private AssetPriceService prices;

    private WatchlistService service;
    private final User user = User.builder().id(1L).build();

    @BeforeEach
    void setUp() {
        service = new WatchlistService(items, cryptoList, stockList, prices, new WatchlistMapperImpl());
    }

    @Test
    void listsTheUsersItemsWithPriceAndYearToDate() {
        WatchlistItem bitcoin = new WatchlistItem(user, CRYPTOCURRENCY, "bitcoin", "Bitcoin", "btc");
        bitcoin.setId(5L);
        WatchlistItem apple = new WatchlistItem(user, STOCK, "AAPL", "Apple", "AAPL");
        apple.setId(6L);
        when(items.findByUserOrderById(user)).thenReturn(List.of(bitcoin, apple));
        AssetPrice price = new AssetPrice(CRYPTOCURRENCY, "bitcoin");
        price.setPrice(120.0);
        price.setPriceDate(LocalDate.of(2026, 3, 10));
        when(prices.pricesWithYearStart(CRYPTOCURRENCY, List.of("bitcoin"))).thenReturn(Map.of("bitcoin", price));
        when(prices.pricesWithYearStart(STOCK, List.of("AAPL"))).thenReturn(Map.of());
        when(prices.yearToDatePercent(price)).thenReturn(20.0);

        List<WatchlistItemResponseDto> result = service.list(user);

        assertEquals(new WatchlistItemResponseDto(5L, CRYPTOCURRENCY, "bitcoin", "Bitcoin", "btc",
                120.0, LocalDate.of(2026, 3, 10), 20.0), result.get(0));
        assertEquals(new WatchlistItemResponseDto(6L, STOCK, "AAPL", "Apple", "AAPL", null, null, null), result.get(1));
    }

    @Test
    void addsACoinByItsIdWithTheNameFromTheCoinList() {
        when(cryptoList.findById("bitcoin")).thenReturn(Optional.of(new CryptoListItem("bitcoin", "btc", "Bitcoin")));
        when(items.save(any())).thenAnswer(call -> call.getArgument(0));

        service.add(user, CRYPTOCURRENCY, "bitcoin");

        ArgumentCaptor<WatchlistItem> saved = ArgumentCaptor.forClass(WatchlistItem.class);
        verify(items).save(saved.capture());
        assertEquals("Bitcoin", saved.getValue().getName());
        assertEquals(user, saved.getValue().getUser());
    }

    @Test
    void addsAStockBySymbol() {
        StockListItem apple = StockListItem.builder().symbol("AAPL").name("Apple").build();
        when(stockList.findBySymbol("AAPL")).thenReturn(Optional.of(apple));
        when(items.save(any())).thenAnswer(call -> call.getArgument(0));

        assertEquals("Apple", service.add(user, STOCK, "AAPL").name());
    }

    @Test
    void rejectsAnUnknownAsset() {
        when(cryptoList.findById("nope")).thenReturn(Optional.empty());

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.add(user, CRYPTOCURRENCY, "nope"));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    @Test
    void rejectsADuplicate() {
        when(items.existsByUserAndAssetCategoryAndExternalId(user, STOCK, "AAPL")).thenReturn(true);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.add(user, STOCK, "AAPL"));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(items, never()).save(any());
    }

    @Test
    void removesOnlyTheUsersOwnItem() {
        WatchlistItem item = new WatchlistItem(user, STOCK, "AAPL", "Apple", "AAPL");
        when(items.findByIdAndUser(5L, user)).thenReturn(Optional.of(item));
        when(items.findByIdAndUser(6L, user)).thenReturn(Optional.empty());

        service.remove(user, 5L);
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.remove(user, 6L));

        verify(items).delete(item);
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    }
}
