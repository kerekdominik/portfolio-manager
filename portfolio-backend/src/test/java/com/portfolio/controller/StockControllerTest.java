package com.portfolio.controller;

import com.portfolio.dto.HoldingUpdateDto;
import com.portfolio.dto.QuantityChangeDto;
import com.portfolio.dto.StockRequestDto;
import com.portfolio.dto.StockResponseDto;
import com.portfolio.entity.User;
import com.portfolio.entity.asset.Stock;
import com.portfolio.entity.enums.QuantityChangeReason;
import com.portfolio.service.impl.HoldingService;
import com.portfolio.service.impl.StockService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.LocalDate;
import java.util.*;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StockControllerTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 1, 15);

    @Mock
    private StockService stockService;
    @Mock
    private HoldingService holdingService;

    @InjectMocks
    private StockController controller;

    private final User user = User.builder().id(1L).email("test@example.com").build();

    @Test
    void addStock_leavesItToTheStockService() {
        StockRequestDto request = new StockRequestDto();

        ResponseEntity<Map<String, String>> response = controller.addStockToPortfolio(request, user);

        assertEquals("Stock added to portfolio successfully", response.getBody().get("message"));
        verify(stockService).add(user, request);
    }

    @Test
    void getAllStocks_answersWithTheHoldingsOfTheUser() {
        List<StockResponseDto> holdings = List.of(new StockResponseDto());
        when(stockService.holdings(user)).thenReturn(holdings);

        assertEquals(holdings, controller.getAllStocksInPortfolio(user).getBody());
    }

    @Test
    void updateStock_leavesItToTheHoldingService() {
        HoldingUpdateDto update = new HoldingUpdateDto(175.0, 4.0, TODAY, 7L, null);

        ResponseEntity<Map<String, String>> response = controller.updateStockInPortfolio(1L, update, user);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(holdingService).update(user, 1L, update);
    }

    @Test
    void deleteStock_leavesItToTheHoldingService() {
        QuantityChangeDto change = new QuantityChangeDto(QuantityChangeReason.MISTAKE, 4.0, null, null);

        ResponseEntity<Map<String, String>> response = controller.deleteStockFromPortfolio(1L, change, user);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(holdingService).remove(user, 1L, change);
    }
}
