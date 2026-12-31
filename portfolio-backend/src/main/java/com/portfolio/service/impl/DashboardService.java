package com.portfolio.service.impl;

import com.portfolio.entity.Portfolio;
import com.portfolio.entity.User;
import com.portfolio.exception.NotFoundException;
import com.portfolio.repository.PortfolioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Map;

/** The figures of the dashboard for the portfolio of a user. */
@Service
@RequiredArgsConstructor
public class DashboardService {

    private final PortfolioRepository portfolios;
    private final PortfolioPriceService prices;
    private final PnlCalculationService pnl;
    private final PortfolioCompositionService composition;
    private final PortfolioValueService values;

    public Map<String, Double> pnlSummary(User user) {
        return pnl.calculatePnlForPortfolio(portfolioWithFreshPrices(user));
    }

    public Map<String, Double> composition(User user) {
        return composition.calculateComposition(portfolioOf(user));
    }

    public Map<String, Double> pnlByGroup(User user) {
        return pnl.calculatePnlForGroups(portfolioWithFreshPrices(user));
    }

    public Map<String, Double> pnlByAsset(User user) {
        return pnl.calculatePnlByAsset(portfolioWithFreshPrices(user));
    }

    public Map<String, Double> values(User user) {
        return values.calculatePortfolioValues(portfolioWithFreshPrices(user));
    }

    private Portfolio portfolioWithFreshPrices(User user) {
        Portfolio portfolio = portfolioOf(user);
        prices.refreshPrices(portfolio);
        return portfolio;
    }

    private Portfolio portfolioOf(User user) {
        return portfolios.findByUser(user).orElseThrow(() -> new NotFoundException("Portfolio not found for user"));
    }
}
