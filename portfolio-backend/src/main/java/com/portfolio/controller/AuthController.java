package com.portfolio.controller;

import com.portfolio.dto.auth.AuthenticationResponseDto;
import com.portfolio.dto.auth.LoginRequestDto;
import com.portfolio.dto.auth.OAuth2CodeRequestDto;
import com.portfolio.dto.auth.RegisterRequestDto;
import com.portfolio.service.impl.AuthService;
import com.portfolio.service.impl.OAuth2CodeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "AuthController", description = "API for authentication")
public class AuthController {
    private final AuthService service;
    private final OAuth2CodeService codeService;

    @PostMapping("/register")
    @Operation(summary = "Register a new user", description = "Registers a new user and returns an authentication token.")
    public ResponseEntity<AuthenticationResponseDto> register(@Valid @RequestBody RegisterRequestDto registerRequestDto) {
        return ResponseEntity.ok(service.register(registerRequestDto));
    }

    @PostMapping("/login")
    @Operation(summary = "Login", description = "Logs in a user and returns an authentication token.")
    public ResponseEntity<AuthenticationResponseDto> login(@Valid @RequestBody LoginRequestDto loginRequestDto) {
        return ResponseEntity.ok(service.login(loginRequestDto));
    }

    @PostMapping("/oauth2/token")
    @Operation(summary = "Finish a Google sign-in", description = "Swaps the one-time code of the sign-in redirect for the authentication token.")
    public ResponseEntity<AuthenticationResponseDto> oauth2Token(@Valid @RequestBody OAuth2CodeRequestDto request) {
        String token = codeService.redeem(request.getCode())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign-in code is invalid or expired"));
        return ResponseEntity.ok(AuthenticationResponseDto.builder().token(token).build());
    }

    @GetMapping("/oauth2/authorize")
    @Operation(summary = "Initiate Google OAuth2 login", description = "Redirects user to Google OAuth2 login page.")
    public void redirectToGoogleAuth(HttpServletResponse response) throws IOException {
        response.sendRedirect("/oauth2/authorization/google");
    }
}
