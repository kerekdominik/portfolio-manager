package com.portfolio.service.impl;

import com.portfolio.entity.Portfolio;
import com.portfolio.entity.User;
import com.portfolio.exception.NotFoundException;
import com.portfolio.repository.PortfolioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    private static final Map<String, Double> FIGURES = Map.of("Bitcoin", 100.0);

    @Mock
    private PortfolioRepository portfolios;
    @Mock
    private PortfolioPriceService portfolioPrices;
    @Mock
    private PnlCalculationService pnlCalculation;
    @Mock
    private PortfolioCompositionService portfolioComposition;
    @Mock
    private PortfolioValueService portfolioValues;

    @InjectMocks
    private DashboardService service;

    private final User user = User.builder().id(1L).email("test@example.com").build();
    private final Portfolio portfolio = new Portfolio();

    private void givenPortfolio() {
        when(portfolios.findByUser(user)).thenReturn(Optional.of(portfolio));
    }

    @Test
    void testPnlSummaryUsesFreshPrices() {
        givenPortfolio();
        when(pnlCalculation.calculatePnlForPortfolio(portfolio)).thenReturn(FIGURES);

        assertEquals(FIGURES, service.pnlSummary(user));

        InOrder order = inOrder(portfolioPrices, pnlCalculation);
        order.verify(portfolioPrices).refreshPrices(portfolio);
        order.verify(pnlCalculation).calculatePnlForPortfolio(portfolio);
    }

    @Test
    void testPnlByGroupUsesFreshPrices() {
        givenPortfolio();
        when(pnlCalculation.calculatePnlForGroups(portfolio)).thenReturn(FIGURES);

        assertEquals(FIGURES, service.pnlByGroup(user));

        InOrder order = inOrder(portfolioPrices, pnlCalculation);
        order.verify(portfolioPrices).refreshPrices(portfolio);
        order.verify(pnlCalculation).calculatePnlForGroups(portfolio);
    }

    @Test
    void testPnlByAssetUsesFreshPrices() {
        givenPortfolio();
        when(pnlCalculation.calculatePnlByAsset(portfolio)).thenReturn(FIGURES);

        assertEquals(FIGURES, service.pnlByAsset(user));

        InOrder order = inOrder(portfolioPrices, pnlCalculation);
        order.verify(portfolioPrices).refreshPrices(portfolio);
        order.verify(pnlCalculation).calculatePnlByAsset(portfolio);
    }

    @Test
    void testValuesUseFreshPrices() {
        givenPortfolio();
        when(portfolioValues.calculatePortfolioValues(portfolio)).thenReturn(FIGURES);

        assertEquals(FIGURES, service.values(user));

        InOrder order = inOrder(portfolioPrices, portfolioValues);
        order.verify(portfolioPrices).refreshPrices(portfolio);
        order.verify(portfolioValues).calculatePortfolioValues(portfolio);
    }

    @Test
    void testCompositionNeedsNoPrices() {
        givenPortfolio();
        when(portfolioComposition.calculateComposition(portfolio)).thenReturn(FIGURES);

        assertEquals(FIGURES, service.composition(user));
        verifyNoInteractions(portfolioPrices);
    }

    @Test
    void testUserWithoutPortfolioIsNotFound() {
        when(portfolios.findByUser(user)).thenReturn(Optional.empty());

        NotFoundException exception = assertThrows(NotFoundException.class, () -> service.values(user));
        assertEquals("Portfolio not found for user", exception.getMessage());
    }
}
