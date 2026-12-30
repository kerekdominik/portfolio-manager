package com.portfolio.entity;

import com.portfolio.entity.enums.AssetCategory;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/** The last known price of a stock or coin, so that providers with low limits are asked rarely. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "asset_price")
public class AssetPrice {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AssetCategory assetCategory;

    /** Stock symbol or CoinGecko coin id. */
    @Column(nullable = false)
    private String externalId;

    private Double price;
    /** The day the price was looked up. */
    private LocalDate priceDate;
    /** The day a stock price was traded, null for coins and where the provider did not tell. */
    private LocalDate tradingDay;
    /** The last day a stock quote was asked for, whether or not it worked. */
    private LocalDate checkedOn;

    private Double yearStartPrice;
    /** The year whose starting price is held. */
    private Integer yearStartYear;
    private LocalDate yearStartCheckedOn;

    public AssetPrice(AssetCategory assetCategory, String externalId) {
        this.assetCategory = assetCategory;
        this.externalId = externalId;
    }

    /** The day the price is from. */
    public LocalDate pricedOn() {
        return tradingDay != null ? tradingDay : priceDate;
    }
}
