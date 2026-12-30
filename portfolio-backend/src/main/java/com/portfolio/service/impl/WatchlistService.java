package com.portfolio.service.impl;

import com.portfolio.dto.WatchlistItemResponseDto;
import com.portfolio.entity.AssetPrice;
import com.portfolio.entity.User;
import com.portfolio.entity.WatchlistItem;
import com.portfolio.entity.enums.AssetCategory;
import com.portfolio.mapper.WatchlistMapper;
import com.portfolio.repository.CryptoListRepository;
import com.portfolio.repository.StockListRepository;
import com.portfolio.repository.WatchlistItemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class WatchlistService {

    private final WatchlistItemRepository items;
    private final CryptoListRepository cryptoList;
    private final StockListRepository stockList;
    private final AssetPriceService prices;
    private final WatchlistMapper mapper;

    public List<WatchlistItemResponseDto> list(User user) {
        List<WatchlistItem> watched = items.findByUserOrderById(user);
        Map<AssetCategory, Map<String, AssetPrice>> byCategory = new EnumMap<>(AssetCategory.class);
        for (AssetCategory category : AssetCategory.values()) {
            byCategory.put(category, prices.pricesWithYearStart(category, watched.stream()
                    .filter(item -> item.getAssetCategory() == category)
                    .map(WatchlistItem::getExternalId)
                    .toList()));
        }
        return watched.stream()
                .map(item -> toDto(item, byCategory.get(item.getAssetCategory()).get(item.getExternalId())))
                .toList();
    }

    /** The new item has no price yet; the next {@link #list} fills it in. */
    public WatchlistItemResponseDto add(User user, AssetCategory type, String externalId) {
        if (type == null || externalId == null || externalId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "type and externalId are required");
        }
        if (items.existsByUserAndAssetCategoryAndExternalId(user, type, externalId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Already on the watchlist");
        }
        WatchlistItem item = switch (type) {
            case CRYPTOCURRENCY -> cryptoList.findById(externalId)
                    .map(coin -> new WatchlistItem(user, type, externalId, coin.getName(), coin.getSymbol()))
                    .orElseThrow(WatchlistService::unknownAsset);
            case STOCK -> stockList.findBySymbol(externalId)
                    .map(stock -> new WatchlistItem(user, type, externalId, stock.getName(), stock.getSymbol()))
                    .orElseThrow(WatchlistService::unknownAsset);
        };
        return toDto(items.save(item), null);
    }

    public void remove(User user, Long id) {
        WatchlistItem item = items.findByIdAndUser(id, user)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Not on the watchlist"));
        items.delete(item);
    }

    private WatchlistItemResponseDto toDto(WatchlistItem item, AssetPrice price) {
        return mapper.toDto(item, price, price == null ? null : prices.yearToDatePercent(price));
    }

    private static ResponseStatusException unknownAsset() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown asset");
    }
}
