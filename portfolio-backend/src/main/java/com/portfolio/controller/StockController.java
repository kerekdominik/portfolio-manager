package com.portfolio.controller;

import com.portfolio.dto.HoldingUpdateDto;
import com.portfolio.dto.QuantityChangeDto;
import com.portfolio.dto.StockRequestDto;
import com.portfolio.dto.StockResponseDto;
import com.portfolio.entity.User;
import com.portfolio.service.impl.HoldingService;
import com.portfolio.service.impl.StockService;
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
@RequestMapping("/api/stock")
@RequiredArgsConstructor
@Tag(name = "StockController", description = "API for managing stocks in portfolios")
public class StockController {

    private static final String MESSAGE = "message";

    private final StockService stockService;
    private final HoldingService holdingService;

    @PostMapping
    @Operation(summary = "Add stock to portfolio", description = "Adds a new stock to the user's portfolio.")
    public ResponseEntity<Map<String, String>> addStockToPortfolio(
            @Valid @RequestBody StockRequestDto stockRequest,
            @AuthenticationPrincipal User user) {

        stockService.add(user, stockRequest);
        return ResponseEntity.ok(Map.of(MESSAGE, "Stock added to portfolio successfully"));
    }

    @GetMapping
    @Operation(summary = "Get all stocks in portfolio", description = "Retrieves all stocks in the user's portfolio.")
    public ResponseEntity<List<StockResponseDto>> getAllStocksInPortfolio(
            @AuthenticationPrincipal User user) {

        return ResponseEntity.ok(stockService.holdings(user));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update stock in portfolio", description = "Updates the details of a stock in the user's portfolio.")
    public ResponseEntity<Map<String, String>> updateStockInPortfolio(
            @PathVariable Long id,
            @Valid @RequestBody HoldingUpdateDto update,
            @AuthenticationPrincipal User user) {

        holdingService.update(user, id, update);
        return ResponseEntity.ok(Map.of(MESSAGE, "Stock updated successfully"));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete stock from portfolio", description = "Removes a stock from the user's portfolio, as sold or as entered by mistake.")
    public ResponseEntity<Map<String, String>> deleteStockFromPortfolio(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) QuantityChangeDto change,
            @AuthenticationPrincipal User user) {

        holdingService.remove(user, id, change);
        return ResponseEntity.ok(Map.of(MESSAGE, "Stock deleted successfully"));
    }
}
