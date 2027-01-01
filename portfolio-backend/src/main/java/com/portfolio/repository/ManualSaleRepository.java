package com.portfolio.repository;

import com.portfolio.entity.ManualSale;
import com.portfolio.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ManualSaleRepository extends JpaRepository<ManualSale, Long> {
    List<ManualSale> findByHoldingId(Long holdingId);

    List<ManualSale> findByUserOrderById(User user);

    @Modifying
    @Query("delete from ManualSale s where s.user = :user")
    void deleteByUser(User user);
}
