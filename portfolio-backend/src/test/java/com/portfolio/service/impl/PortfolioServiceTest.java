package com.portfolio.service.impl;

import com.portfolio.entity.Portfolio;
import com.portfolio.entity.User;
import com.portfolio.exception.NotFoundException;
import com.portfolio.repository.PortfolioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PortfolioServiceTest {

    @Mock
    private PortfolioRepository portfolios;

    @InjectMocks
    private PortfolioService service;

    private final User user = User.builder().id(1L).build();

    @Test
    void portfolioOf_findsTheOneOfTheUser() {
        Portfolio portfolio = new Portfolio();
        when(portfolios.findByUser(user)).thenReturn(Optional.of(portfolio));

        assertSame(portfolio, service.portfolioOf(user));
    }

    @Test
    void portfolioOf_withoutOne_isNotFound() {
        when(portfolios.findByUser(user)).thenReturn(Optional.empty());

        NotFoundException exception = assertThrows(NotFoundException.class, () -> service.portfolioOf(user));
        assertEquals("Portfolio not found for user", exception.getMessage());
    }
}
