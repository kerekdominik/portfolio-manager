package com.portfolio.controller;

import com.portfolio.dto.MainCurrencyRequestDto;
import com.portfolio.dto.MainCurrencyResponseDto;
import com.portfolio.dto.UserResponseDto;
import com.portfolio.entity.User;
import com.portfolio.service.impl.MainCurrencyService;
import com.portfolio.service.impl.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
@Tag(name = "UserController", description = "API for user-related operations")
public class UserController {

    private final UserService userService;
    private final MainCurrencyService mainCurrencyService;

    @GetMapping("/me")
    @Operation(
            summary = "Get current user details",
            description = "Retrieves the details of the currently authenticated user."
    )
    public ResponseEntity<UserResponseDto> getCurrentUser(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(userService.get(user));
    }

    @GetMapping("/me/currency")
    @Operation(summary = "Get the main currency", description = "With today's rate from US dollars, or the last earlier one.")
    public MainCurrencyResponseDto getMainCurrency(@AuthenticationPrincipal User user) {
        return mainCurrencyService.get(user);
    }

    @PutMapping("/me/currency")
    @Operation(summary = "Change the main currency", description = "Only changes how amounts are shown, not how they are stored.")
    public MainCurrencyResponseDto changeMainCurrency(@Valid @RequestBody MainCurrencyRequestDto request,
                                                      @AuthenticationPrincipal User user) {
        return mainCurrencyService.change(user, request.currency());
    }
}
