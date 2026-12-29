package com.portfolio.configuration.security;

import com.portfolio.configuration.AppProperties;
import com.portfolio.dto.auth.AuthenticationResponseDto;
import com.portfolio.exception.PasswordAccountException;
import com.portfolio.service.impl.OAuth2CodeService;
import com.portfolio.service.impl.OAuth2Service;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;

import java.io.IOException;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OAuth2SuccessHandlerTest {

    @Mock
    private OAuth2Service oAuth2AuthService;

    @Mock
    private OAuth2CodeService codeService;

    private OAuth2SuccessHandler oAuth2SuccessHandler;

    @Mock
    private HttpServletRequest request;

    @Mock
    private HttpServletResponse response;

    @Mock
    private Authentication authentication;

    @Mock
    private OAuth2User oAuth2User;

    @BeforeEach
    void setUp() {
        oAuth2SuccessHandler = new OAuth2SuccessHandler(oAuth2AuthService, codeService, new AppProperties(null, null));
    }

    @Test
    void testOnAuthenticationSuccess() throws IOException {
        // Arrange
        when(authentication.getPrincipal()).thenReturn(oAuth2User);
        when(oAuth2User.getAttribute("email")).thenReturn("john.doe@example.com");
        when(oAuth2User.getAttribute("given_name")).thenReturn("John");
        when(oAuth2User.getAttribute("family_name")).thenReturn("Doe");

        AuthenticationResponseDto authResponse = AuthenticationResponseDto.builder()
                .token("mocked-jwt-token")
                .build();

        when(oAuth2AuthService.authenticateWithOAuth2("john.doe@example.com", "John", "Doe")).thenReturn(authResponse);

        when(codeService.issue("mocked-jwt-token")).thenReturn("one-time");

        // Act
        oAuth2SuccessHandler.onAuthenticationSuccess(request, response, authentication);

        // Assert
        String expectedRedirectUrl = "http://localhost:4200/oauth2/redirect?code=one-time";
        verify(response).sendRedirect(expectedRedirectUrl);

        verify(oAuth2AuthService).authenticateWithOAuth2("john.doe@example.com", "John", "Doe");
    }

    @Test
    void testRedirectUsesConfiguredFrontendUrl() throws IOException {
        oAuth2SuccessHandler = new OAuth2SuccessHandler(oAuth2AuthService, codeService,
                new AppProperties("https://portfolio.example.com/", null));
        when(authentication.getPrincipal()).thenReturn(oAuth2User);
        when(oAuth2User.getAttribute("email")).thenReturn("john.doe@example.com");
        when(oAuth2AuthService.authenticateWithOAuth2("john.doe@example.com", null, null))
                .thenReturn(AuthenticationResponseDto.builder().token("t").build());

        when(codeService.issue("t")).thenReturn("c");

        oAuth2SuccessHandler.onAuthenticationSuccess(request, response, authentication);

        verify(response).sendRedirect("https://portfolio.example.com/oauth2/redirect?code=c");
    }

    @Test
    void aPasswordAccountIsSentBackWithTheReason() throws IOException {
        when(authentication.getPrincipal()).thenReturn(oAuth2User);
        when(oAuth2User.getAttribute("email")).thenReturn("john.doe@example.com");
        when(oAuth2AuthService.authenticateWithOAuth2("john.doe@example.com", null, null))
                .thenThrow(new PasswordAccountException());

        oAuth2SuccessHandler.onAuthenticationSuccess(request, response, authentication);

        verify(response).sendRedirect("http://localhost:4200/oauth2/redirect?error=password-account");
        verifyNoInteractions(codeService);
    }
}
