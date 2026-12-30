package com.portfolio.repository;

import com.portfolio.entity.Portfolio;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface PortfolioAssetRepository extends JpaRepository<PortfolioAsset, Long> {
    List<PortfolioAsset> findByPortfolio(Portfolio portfolio);

    Optional<PortfolioAsset> findByIdAndPortfolio(Long id, Portfolio portfolio);

    List<PortfolioAsset> findByGroupId(Long groupId);

    long countByPortfolioUser(User user);

    @Query("select min(a.purchaseDate) from PortfolioAsset a")
    Optional<LocalDate> findEarliestPurchaseDate();

    @Query("select distinct a.purchaseDate from PortfolioAsset a where a.portfolio.user = :user and a.purchaseDate is not null")
    List<LocalDate> findPurchaseDates(User user);
}
