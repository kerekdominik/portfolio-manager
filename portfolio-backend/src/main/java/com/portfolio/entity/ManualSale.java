package com.portfolio.entity;

import com.portfolio.entity.asset.CommonAsset;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/** What was sold of a holding on one day. It is kept when the holding itself is gone, as it is once all of it is sold. */
@Entity
@Getter
@NoArgsConstructor
@Table(name = "manual_sale")
public class ManualSale {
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

    @Column(name = "sale_day", nullable = false)
    private LocalDate day;

    @Column(nullable = false, precision = 38, scale = 18)
    private BigDecimal quantity;

    /** For one piece. */
    @Column(nullable = false, precision = 38, scale = 18)
    private BigDecimal price;
    @Column(nullable = false, length = 3)
    private String priceCurrency;

    /** What one piece had cost, in the same currency, and when. A holding sold completely no longer tells. */
    @Column(nullable = false, precision = 38, scale = 18)
    private BigDecimal purchasePrice;
    private LocalDate purchaseDate;
    /** Whether the holding was paid from a bank account that is not in the app. */
    @Column(nullable = false)
    private boolean paidFromOutside;

    public ManualSale(PortfolioAsset holding, LocalDate day, BigDecimal quantity, BigDecimal price, String priceCurrency) {
        this.user = holding.getPortfolio().getUser();
        this.holdingId = holding.getId();
        this.asset = holding.getAsset();
        this.day = day;
        this.quantity = quantity;
        this.price = price;
        this.priceCurrency = priceCurrency;
        this.purchasePrice = BigDecimal.valueOf(holding.getPriceWhenBought());
        this.purchaseDate = holding.getPurchaseDate();
        this.paidFromOutside = holding.isPaidFromOutside();
    }
}
