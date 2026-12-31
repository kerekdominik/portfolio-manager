package com.portfolio.controller;

import com.portfolio.dto.StockListItemResponseDto;
import com.portfolio.service.impl.StockService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExternalStockControllerTest {

    @Mock
    private StockService stockService;

    @InjectMocks
    private ExternalStockController controller;

    @Test
    void getAllStockDetails_answersWithTheKnownOnes() {
        List<StockListItemResponseDto> known = List.of(new StockListItemResponseDto("AAPL", "Apple Inc.", "NASDAQ", "Stock", "Active"));
        when(stockService.knownStocks()).thenReturn(known);

        assertEquals(known, controller.getAllStockDetails().getBody());
    }
}
