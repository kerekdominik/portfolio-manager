package com.portfolio.controller;

import com.portfolio.dto.WatchlistItemRequestDto;
import com.portfolio.dto.WatchlistItemResponseDto;
import com.portfolio.entity.User;
import com.portfolio.service.impl.WatchlistService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;

import static com.portfolio.entity.enums.AssetCategory.STOCK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WatchlistControllerTest {

    @Mock
    private WatchlistService service;
    @InjectMocks
    private WatchlistController controller;

    private final User user = User.builder().id(1L).build();
    private final WatchlistItemResponseDto apple =
            new WatchlistItemResponseDto(5L, STOCK, "AAPL", "Apple", "AAPL", null, null, null);

    @Test
    void passesEveryCallOnForTheSignedInUser() {
        when(service.list(user)).thenReturn(List.of(apple));
        when(service.add(user, STOCK, "AAPL")).thenReturn(apple);

        assertEquals(List.of(apple), controller.list(user));
        assertEquals(apple, controller.add(new WatchlistItemRequestDto(STOCK, "AAPL"), user));
        assertEquals(HttpStatus.NO_CONTENT, controller.remove(5L, user).getStatusCode());
        verify(service).remove(user, 5L);
    }
}
