package com.portfolio.entity;

import com.portfolio.entity.asset.Stock;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PortfolioAssetTest {

    @Test
    void testValuesComeFromPricesAndQuantity() {
        PortfolioAsset holding = new PortfolioAsset(5L, new Portfolio(), new Stock("AAPL", "Apple", "NASDAQ"), null,
                4, LocalDate.of(2026, 1, 5), 100, 90, false);

        assertEquals(400, holding.getOriginalValue());
        assertEquals(360, holding.getCurrentValue());
        assertEquals(-40, holding.getPnl());
    }
}
