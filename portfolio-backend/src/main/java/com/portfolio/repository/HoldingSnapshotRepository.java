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

    /** Of all users, because it tells since when the app saves them. */
    @Query("select min(s.day) from HoldingSnapshot s")
    Optional<LocalDate> findFirstDay();

    /** For each holding the first saved day that has a price. */
    @Query("select s from HoldingSnapshot s where s.user = :user and s.day = ("
            + "select min(o.day) from HoldingSnapshot o where o.holdingId = s.holdingId and o.price is not null)")
    List<HoldingSnapshot> findFirstWithPrice(User user);

    /** For each holding the last saved day that is not after the given one. */
    @Query("select s from HoldingSnapshot s where s.user = :user and s.day = ("
            + "select max(o.day) from HoldingSnapshot o where o.holdingId = s.holdingId and o.day <= :day)")
    List<HoldingSnapshot> findLastUntil(User user, LocalDate day);

    /** One statement, because a user has a row per holding and day. */
    @Modifying
    @Query("delete from HoldingSnapshot s where s.user = :user")
    void deleteByUser(User user);
}
