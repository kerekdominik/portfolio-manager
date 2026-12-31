package com.portfolio.dto.external.api.crypto;

import lombok.Data;

/** A coin in the list of CoinGecko. */
@Data
public class CoinGeckoListItem {
    private String id;
    private String symbol;
    private String name;
}
