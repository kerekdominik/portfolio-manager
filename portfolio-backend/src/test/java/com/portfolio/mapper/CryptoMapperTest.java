package com.portfolio.mapper;

import com.portfolio.dto.CryptoListItemResponseDto;
import com.portfolio.dto.CryptoRequestDto;
import com.portfolio.dto.CryptoResponseDto;
import com.portfolio.entity.Group;
import com.portfolio.entity.Portfolio;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.User;
import com.portfolio.entity.asset.Crypto;
import com.portfolio.entity.asset.external.CryptoListItem;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class CryptoMapperTest {

    private static final LocalDate BOUGHT = LocalDate.of(2026, 1, 5);

    private final CryptoMapper mapper = Mappers.getMapper(CryptoMapper.class);
    private final Crypto bitcoin = new Crypto("bitcoin", "Bitcoin", "btc");
    private final Portfolio portfolio = new Portfolio();

    @Test
    void toDto_showsTheHoldingWithItsCoinAndGroup() {
        bitcoin.setId(9L);
        CryptoResponseDto dto = mapper.toDto(
                new PortfolioAsset(5L, portfolio, bitcoin, new Group("Long term", new User()), 2, BOUGHT, 100, 150), bitcoin);

        assertEquals(5L, dto.getId());
        assertEquals("bitcoin", dto.getCoinId());
        assertEquals("Bitcoin", dto.getName());
        assertEquals("btc", dto.getSymbol());
        assertEquals(2, dto.getQuantity());
        assertEquals(100, dto.getPrice());
        assertEquals(200, dto.getOriginalValue());
        assertEquals(150, dto.getCurrentPrice());
        assertEquals(300, dto.getCurrentValue());
        assertEquals(100, dto.getPnl());
        assertEquals(BOUGHT, dto.getPurchaseDate());
        assertEquals("Long term", dto.getGroupName());
    }

    @Test
    void toDto_withoutAGroup_hasNoGroupName() {
        assertNull(mapper.toDto(new PortfolioAsset(5L, portfolio, bitcoin, null, 2, null, 100, 150), bitcoin).getGroupName());
    }

    @Test
    void toHolding_takesWhatWasEnteredAndLeavesTheGroupOut() {
        bitcoin.setId(9L);
        portfolio.setId(7L);

        PortfolioAsset holding = mapper.toHolding(new CryptoRequestDto("bitcoin", 100.0, 2.0, BOUGHT, 3L), portfolio, bitcoin, 150);

        assertNull(holding.getId());
        assertSame(portfolio, holding.getPortfolio());
        assertSame(bitcoin, holding.getAsset());
        assertNull(holding.getGroup());
        assertEquals(2, holding.getQuantity());
        assertEquals(BOUGHT, holding.getPurchaseDate());
        assertEquals(100, holding.getPriceWhenBought());
        assertEquals(150, holding.getCurrentPrice());
    }

    @Test
    void toDto_copiesAKnownCoin() {
        CryptoListItemResponseDto dto = mapper.toDto(new CryptoListItem("bitcoin", "btc", "Bitcoin"));

        assertEquals("bitcoin", dto.getId());
        assertEquals("btc", dto.getSymbol());
        assertEquals("Bitcoin", dto.getName());
    }
}
