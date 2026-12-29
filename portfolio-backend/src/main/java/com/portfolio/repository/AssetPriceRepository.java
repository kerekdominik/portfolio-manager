package com.portfolio.repository;

import com.portfolio.entity.AssetPrice;
import com.portfolio.entity.enums.AssetCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AssetPriceRepository extends JpaRepository<AssetPrice, Long> {
    List<AssetPrice> findByAssetCategoryAndExternalIdIn(AssetCategory assetCategory, Collection<String> externalIds);

    Optional<AssetPrice> findFirstByPriceDateNotNullOrderByPriceDateDesc();
}
