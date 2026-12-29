package com.portfolio.service.impl;

import com.portfolio.entity.Portfolio;
import com.portfolio.entity.User;
import com.portfolio.exception.PasswordAccountException;
import com.portfolio.repository.PortfolioRepository;
import com.portfolio.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OAuth2ServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PortfolioRepository portfolioRepository;
    @Mock
    private JwtService jwtService;
    @InjectMocks
    private OAuth2Service service;

    @Test
    void anAccountWithAPasswordIsNotOpenedByGoogle() {
        User user = new User();
        user.setPassword("$2a$10$hash");
        when(userRepository.findByEmail("a@example.com")).thenReturn(Optional.of(user));

        assertThrows(PasswordAccountException.class, () -> service.authenticateWithOAuth2("a@example.com", "A", "B"));

        verifyNoInteractions(jwtService, portfolioRepository);
    }

    @Test
    void anAccountWithoutAPasswordSignsIn() {
        User user = new User();
        when(userRepository.findByEmail("a@example.com")).thenReturn(Optional.of(user));
        when(portfolioRepository.findByUser(user)).thenReturn(Optional.of(new Portfolio()));
        when(jwtService.generateToken(user)).thenReturn("jwt");

        assertEquals("jwt", service.authenticateWithOAuth2("a@example.com", "A", "B").getToken());
        verify(userRepository, never()).save(any());
    }
}
