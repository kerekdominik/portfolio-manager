package com.portfolio.entity;

import com.portfolio.entity.asset.CommonAsset;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;

import java.time.LocalDate;

@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "portfolio_asset")
@DynamicUpdate // saving a new price must not put back a quantity that was changed during the price lookup
public class PortfolioAsset {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "portfolio_id")
    private Portfolio portfolio;

    @ManyToOne(optional = false)
    @JoinColumn(name = "asset_id")
    private CommonAsset asset;

    @ManyToOne
    @JoinColumn(name = "group_id")
    private Group group;

    private double quantity;
    private LocalDate purchaseDate;
    private double priceWhenBought;
    private double currentPrice;
    /** The user said that the money for it came from a bank account that is not in the app. */
    @Column(nullable = false)
    private boolean paidFromOutside;

    public PortfolioAsset(Long id, Portfolio portfolio, CommonAsset asset, Group group, double quantity, LocalDate purchaseDate,
                          double priceWhenBought, double currentPrice) {
        this.id = id;
        this.portfolio = portfolio;
        this.asset = asset;
        this.group = group;
        this.quantity = quantity;
        this.purchaseDate = purchaseDate;
        this.priceWhenBought = priceWhenBought;
        this.currentPrice = currentPrice;
    }

    public double getOriginalValue() {
        return priceWhenBought * quantity;
    }

    public double getCurrentValue() {
        return currentPrice * quantity;
    }

    public double getPnl() {
        return (currentPrice - priceWhenBought) * quantity;
    }
}
