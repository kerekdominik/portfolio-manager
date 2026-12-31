package com.portfolio.controller;

import com.portfolio.dto.StockListItemResponseDto;
import com.portfolio.service.impl.StockService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/stock")
@RequiredArgsConstructor
@Tag(name = "ExternalStockController", description = "API for external stock data management")
public class ExternalStockController {

    private final StockService stockService;

    @GetMapping("/list")
    @Operation(
            summary = "Retrieve all stock details",
            description = "Fetches a list of all available stocks from the database, including symbol, name, exchange, asset type, and status."
    )
    public ResponseEntity<List<StockListItemResponseDto>> getAllStockDetails() {
        return ResponseEntity.ok(stockService.knownStocks());
    }
}
