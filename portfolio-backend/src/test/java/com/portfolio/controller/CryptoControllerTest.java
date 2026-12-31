package com.portfolio.controller;

import com.portfolio.dto.CryptoRequestDto;
import com.portfolio.dto.CryptoResponseDto;
import com.portfolio.dto.HoldingUpdateDto;
import com.portfolio.dto.QuantityChangeDto;
import com.portfolio.entity.User;
import com.portfolio.entity.asset.Crypto;
import com.portfolio.entity.enums.QuantityChangeReason;
import com.portfolio.service.impl.CryptoService;
import com.portfolio.service.impl.HoldingService;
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
class CryptoControllerTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 1, 15);

    @Mock
    private CryptoService cryptoService;
    @Mock
    private HoldingService holdingService;

    @InjectMocks
    private CryptoController controller;

    private final User user = User.builder().id(1L).email("test@example.com").build();

    @Test
    void addCrypto_leavesItToTheCryptoService() {
        CryptoRequestDto request = new CryptoRequestDto("bitcoin", 1.0, 1.0, null, null);

        ResponseEntity<Map<String, String>> response = controller.addCryptoToPortfolio(request, user);

        assertEquals("Crypto added to portfolio successfully", response.getBody().get("message"));
        verify(cryptoService).add(user, request);
    }

    @Test
    void getAllCryptos_answersWithTheHoldingsOfTheUser() {
        List<CryptoResponseDto> holdings = List.of(new CryptoResponseDto());
        when(cryptoService.holdings(user)).thenReturn(holdings);

        assertEquals(holdings, controller.getAllCryptosInPortfolio(user).getBody());
    }

    @Test
    void updateCrypto_leavesItToTheHoldingService() {
        HoldingUpdateDto update = new HoldingUpdateDto(175.0, 4.0, TODAY, 7L, null);

        ResponseEntity<Map<String, String>> response = controller.updateCryptoInPortfolio(1L, update, user);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(holdingService).update(user, 1L, update);
    }

    @Test
    void deleteCrypto_leavesItToTheHoldingService() {
        QuantityChangeDto change = new QuantityChangeDto(QuantityChangeReason.MISTAKE, 4.0, null, null);

        ResponseEntity<Map<String, String>> response = controller.deleteCryptoFromPortfolio(1L, change, user);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(holdingService).remove(user, 1L, change);
    }
}
