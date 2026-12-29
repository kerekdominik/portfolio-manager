package com.portfolio.repository;

import com.portfolio.entity.User;
import com.portfolio.entity.WatchlistItem;
import com.portfolio.entity.enums.AssetCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WatchlistItemRepository extends JpaRepository<WatchlistItem, Long> {
    List<WatchlistItem> findByUserOrderById(User user);

    Optional<WatchlistItem> findByIdAndUser(Long id, User user);

    boolean existsByUserAndAssetCategoryAndExternalId(User user, AssetCategory assetCategory, String externalId);
}
