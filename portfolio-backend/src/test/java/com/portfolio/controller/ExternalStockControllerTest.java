package com.portfolio.controller;

import com.portfolio.service.impl.StockService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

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
        List<Map<String, String>> known = List.of(Map.of("symbol", "AAPL", "name", "Apple Inc."));
        when(stockService.knownStocks()).thenReturn(known);

        assertEquals(known, controller.getAllStockDetails().getBody());
    }
}
