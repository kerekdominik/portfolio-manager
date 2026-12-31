package com.portfolio.service.impl;

import com.portfolio.entity.Portfolio;
import com.portfolio.entity.User;
import com.portfolio.exception.NotFoundException;
import com.portfolio.repository.PortfolioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Finds the portfolio of a user. */
@Service
@RequiredArgsConstructor
public class PortfolioService {

    private final PortfolioRepository portfolios;

    public Portfolio portfolioOf(User user) {
        return portfolios.findByUser(user).orElseThrow(() -> new NotFoundException("Portfolio not found for user"));
    }
}
