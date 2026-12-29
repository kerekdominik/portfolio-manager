package com.portfolio.controller;

import com.portfolio.dto.WatchlistItemRequestDto;
import com.portfolio.dto.WatchlistItemResponseDto;
import com.portfolio.entity.User;
import com.portfolio.service.impl.WatchlistService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/watchlist")
@RequiredArgsConstructor
@Tag(name = "WatchlistController", description = "API for the assets a user follows without holding them")
public class WatchlistController {

    private final WatchlistService watchlistService;

    @GetMapping
    @Operation(summary = "Get the watchlist", description = "Each item with its price and year-to-date change.")
    public List<WatchlistItemResponseDto> list(@AuthenticationPrincipal User user) {
        return watchlistService.list(user);
    }

    @PostMapping
    @Operation(summary = "Add to the watchlist", description = "Adds a stock by symbol or a coin by CoinGecko id.")
    public WatchlistItemResponseDto add(@RequestBody WatchlistItemRequestDto request,
                                        @AuthenticationPrincipal User user) {
        return watchlistService.add(user, request.type(), request.externalId());
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Remove from the watchlist")
    public ResponseEntity<Void> remove(@PathVariable Long id, @AuthenticationPrincipal User user) {
        watchlistService.remove(user, id);
        return ResponseEntity.noContent().build();
    }
}
