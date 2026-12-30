package com.portfolio.entity;

import com.portfolio.entity.asset.CommonAsset;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** A holding as it was on one day. It is kept when the holding itself is deleted. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "holding_snapshot")
public class HoldingSnapshot {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    /** Not a reference, because the holding may be gone. */
    @Column(nullable = false)
    private Long holdingId;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "asset_id")
    private CommonAsset asset;

    @Column(name = "snapshot_day", nullable = false)
    private LocalDate day;

    @Column(nullable = false, precision = 38, scale = 18)
    private BigDecimal quantity;

    /** Null, like its currency and date, if no price was ever known. */
    @Column(precision = 38, scale = 18)
    private BigDecimal price;
    @Column(length = 3)
    private String priceCurrency;
    /** The day the price is from, which can be earlier than the saved day. */
    private LocalDate priceDate;

    public HoldingSnapshot(Long holdingId, LocalDate day) {
        this.holdingId = holdingId;
        this.day = day;
    }
}
