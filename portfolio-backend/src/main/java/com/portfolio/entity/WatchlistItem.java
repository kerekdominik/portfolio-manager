package com.portfolio.entity;

import com.portfolio.entity.enums.AssetCategory;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "watchlist_item")
public class WatchlistItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AssetCategory assetCategory;

    /** Stock symbol or CoinGecko coin id. */
    @Column(nullable = false)
    private String externalId;

    private String name;
    private String symbol;

    public WatchlistItem(User user, AssetCategory assetCategory, String externalId, String name, String symbol) {
        this.user = user;
        this.assetCategory = assetCategory;
        this.externalId = externalId;
        this.name = name;
        this.symbol = symbol;
    }
}
