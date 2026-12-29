package com.portfolio.configuration.security;

import com.portfolio.service.impl.JwtService;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.MalformedJwtException;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtAuthFilterTest {

    @Mock
    private JwtService jwtService;
    @Mock
    private UserDetailsService userDetailsService;
    @Mock
    private FilterChain chain;

    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private MockHttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/stock");
        request.setServletPath("/api/stock");
        request.addHeader("Authorization", "Bearer some-token");
        return request;
    }

    static Stream<RuntimeException> unusableTokens() {
        return Stream.of(new ExpiredJwtException(null, null, "expired"), new MalformedJwtException("garbled"),
                new IllegalArgumentException("empty"));
    }

    // the request goes on unauthenticated, so the entry point answers 401 instead of a 500
    @ParameterizedTest
    @MethodSource("unusableTokens")
    void anUnusableToken_isIgnored(RuntimeException failure) throws Exception {
        MockHttpServletRequest request = request();
        when(jwtService.extractEmail("some-token")).thenThrow(failure);

        new JwtAuthFilter(jwtService, userDetailsService).doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void aTokenOfADeletedAccount_isIgnored() throws Exception {
        MockHttpServletRequest request = request();
        when(jwtService.extractEmail("some-token")).thenReturn("gone@example.com");
        when(userDetailsService.loadUserByUsername("gone@example.com")).thenThrow(new UsernameNotFoundException("gone"));

        new JwtAuthFilter(jwtService, userDetailsService).doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }
}
