package com.portfolio.repository;

import com.portfolio.entity.HoldingSnapshot;
import com.portfolio.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface HoldingSnapshotRepository extends JpaRepository<HoldingSnapshot, Long> {
    Optional<HoldingSnapshot> findByHoldingIdAndDay(Long holdingId, LocalDate day);

    List<HoldingSnapshot> findByHoldingId(Long holdingId);

    /** One statement, because a user has a row per holding and day. */
    @Modifying
    @Query("delete from HoldingSnapshot s where s.user = :user")
    void deleteByUser(User user);
}
