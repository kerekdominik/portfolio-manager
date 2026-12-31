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
    private final PortfolioPriceService portfolioPrices;
    private final PnlCalculationService pnlCalculation;
    private final PortfolioCompositionService portfolioComposition;
    private final PortfolioValueService portfolioValues;

    public Map<String, Double> pnlSummary(User user) {
        return pnlCalculation.calculatePnlForPortfolio(portfolioWithFreshPrices(user));
    }

    public Map<String, Double> composition(User user) {
        return portfolioComposition.calculateComposition(portfolioOf(user));
    }

    public Map<String, Double> pnlByGroup(User user) {
        return pnlCalculation.calculatePnlForGroups(portfolioWithFreshPrices(user));
    }

    public Map<String, Double> pnlByAsset(User user) {
        return pnlCalculation.calculatePnlByAsset(portfolioWithFreshPrices(user));
    }

    public Map<String, Double> values(User user) {
        return portfolioValues.calculatePortfolioValues(portfolioWithFreshPrices(user));
    }

    private Portfolio portfolioWithFreshPrices(User user) {
        Portfolio portfolio = portfolioOf(user);
        portfolioPrices.refreshPrices(portfolio);
        return portfolio;
    }

    private Portfolio portfolioOf(User user) {
        return portfolios.findByUser(user).orElseThrow(() -> new NotFoundException("Portfolio not found for user"));
    }
}
