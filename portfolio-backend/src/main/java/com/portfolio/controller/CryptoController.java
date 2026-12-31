package com.portfolio.controller;

import com.portfolio.dto.CryptoRequestDto;
import com.portfolio.dto.CryptoResponseDto;
import com.portfolio.dto.HoldingUpdateDto;
import com.portfolio.dto.QuantityChangeDto;
import com.portfolio.entity.User;
import com.portfolio.service.impl.CryptoService;
import com.portfolio.service.impl.HoldingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/crypto")
@RequiredArgsConstructor
@Tag(name = "CryptoController", description = "API for managing cryptocurrencies in portfolios")
public class CryptoController {

    private static final String MESSAGE = "message";

    private final CryptoService cryptoService;
    private final HoldingService holdingService;

    @PostMapping
    @Operation(summary = "Add cryptocurrency to portfolio", description = "Adds a new cryptocurrency to the user's portfolio.")
    public ResponseEntity<Map<String, String>> addCryptoToPortfolio(
            @Valid @RequestBody CryptoRequestDto cryptoRequest,
            @AuthenticationPrincipal User user) {

        cryptoService.add(user, cryptoRequest);
        return ResponseEntity.ok(Map.of(MESSAGE, "Crypto added to portfolio successfully"));
    }

    @GetMapping
    @Operation(summary = "Get all cryptocurrencies in portfolio", description = "Retrieves all cryptocurrencies in the user's portfolio.")
    public ResponseEntity<List<CryptoResponseDto>> getAllCryptosInPortfolio(
            @AuthenticationPrincipal User user) {

        return ResponseEntity.ok(cryptoService.holdings(user));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update cryptocurrency in portfolio", description = "Updates the details of a cryptocurrency in the user's portfolio.")
    public ResponseEntity<Map<String, String>> updateCryptoInPortfolio(
            @PathVariable Long id,
            @Valid @RequestBody HoldingUpdateDto update,
            @AuthenticationPrincipal User user) {

        holdingService.update(user, id, update);
        return ResponseEntity.ok(Map.of(MESSAGE, "Crypto updated successfully"));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete cryptocurrency from portfolio", description = "Removes a cryptocurrency from the user's portfolio, as sold or as entered by mistake.")
    public ResponseEntity<Map<String, String>> deleteCryptoFromPortfolio(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) QuantityChangeDto change,
            @AuthenticationPrincipal User user) {

        holdingService.remove(user, id, change);
        return ResponseEntity.ok(Map.of(MESSAGE, "Crypto deleted successfully"));
    }
}
