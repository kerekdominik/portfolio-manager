package com.portfolio.entity;

import com.portfolio.entity.asset.Stock;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertSame;

class ManualSaleTest {

    @Test
    void testKeepsWhatItNeedsOnceTheHoldingIsGone() {
        User user = User.builder().id(1L).build();
        Portfolio portfolio = new Portfolio();
        portfolio.setUser(user);
        Stock stock = new Stock("AAPL", "Apple", "NASDAQ");
        LocalDate day = LocalDate.of(2026, 1, 3);
        PortfolioAsset holding = new PortfolioAsset(5L, portfolio, stock, null, 10, day, 100, 110, false);

        ManualSale sale = new ManualSale(holding, day, BigDecimal.ONE, BigDecimal.TEN, "USD");

        assertSame(user, sale.getUser());
        assertSame(stock, sale.getAsset());
        assertEquals(5L, sale.getHoldingId());
        assertEquals(day, sale.getDay());
        assertEquals(BigDecimal.ONE, sale.getQuantity());
        assertEquals(BigDecimal.TEN, sale.getPrice());
        assertEquals("USD", sale.getPriceCurrency());
        assertEquals(new BigDecimal("100.0"), sale.getPurchasePrice());
        assertEquals(day, sale.getPurchaseDate());
        assertFalse(sale.isPaidFromOutside());
        holding.setPaidFromOutside(true);
        assertTrue(new ManualSale(holding, day, BigDecimal.ONE, BigDecimal.TEN, "USD").isPaidFromOutside());
    }
}
