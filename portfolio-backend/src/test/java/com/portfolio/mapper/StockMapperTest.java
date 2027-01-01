package com.portfolio.mapper;

import com.portfolio.dto.StockListItemResponseDto;
import com.portfolio.dto.StockRequestDto;
import com.portfolio.dto.StockResponseDto;
import com.portfolio.entity.Group;
import com.portfolio.entity.Portfolio;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.User;
import com.portfolio.entity.asset.Stock;
import com.portfolio.entity.asset.external.StockListItem;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class StockMapperTest {

    private static final LocalDate BOUGHT = LocalDate.of(2026, 1, 5);

    private final StockMapper mapper = Mappers.getMapper(StockMapper.class);
    private final Stock apple = new Stock("AAPL", "Apple", "NASDAQ");
    private final Portfolio portfolio = new Portfolio();

    @Test
    void toDto_showsTheHoldingWithItsStockAndGroup() {
        apple.setId(9L);
        StockResponseDto dto = mapper.toDto(
                new PortfolioAsset(5L, portfolio, apple, new Group("Tech", new User()), 2, BOUGHT, 100, 110, false));

        assertEquals(5L, dto.getId());
        assertEquals("AAPL", dto.getSymbol());
        assertEquals("Apple", dto.getName());
        assertNull(dto.getExchange());
        assertEquals(2, dto.getQuantity());
        assertEquals(100, dto.getPrice());
        assertEquals(200, dto.getOriginalValue());
        assertEquals(110, dto.getCurrentPrice());
        assertEquals(220, dto.getCurrentValue());
        assertEquals(20, dto.getPnl());
        assertEquals(BOUGHT, dto.getPurchaseDate());
        assertEquals("Tech", dto.getGroupName());
    }

    @Test
    void toDto_withoutAGroup_hasNoGroupName() {
        assertNull(mapper.toDto(new PortfolioAsset(5L, portfolio, apple, null, 2, null, 100, 110, false)).getGroupName());
    }

    @Test
    void toHolding_takesWhatWasEnteredAndLeavesTheGroupOut() {
        apple.setId(9L);
        portfolio.setId(7L);
        StockRequestDto request = new StockRequestDto();
        request.setSymbol("AAPL");
        request.setPrice(100.0);
        request.setQuantity(2.0);
        request.setPurchaseDate(BOUGHT);
        request.setGroupId(3L);

        PortfolioAsset holding = mapper.toHolding(request, portfolio, apple, 110);

        assertNull(holding.getId());
        assertSame(portfolio, holding.getPortfolio());
        assertSame(apple, holding.getAsset());
        assertNull(holding.getGroup());
        assertEquals(2, holding.getQuantity());
        assertEquals(BOUGHT, holding.getPurchaseDate());
        assertEquals(100, holding.getPriceWhenBought());
        assertEquals(110, holding.getCurrentPrice());
    }

    @Test
    void toDto_copiesAKnownStock() {
        assertEquals(new StockListItemResponseDto("AAPL", "Apple", "NASDAQ", "Stock", "Active"),
                mapper.toDto(new StockListItem("AAPL", "Apple", "NASDAQ", "Stock", "Active")));
    }
}
