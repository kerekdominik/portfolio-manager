package com.portfolio.controller;

import com.portfolio.entity.User;
import com.portfolio.service.impl.DashboardService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

/** Each endpoint answers with its own figures of the signed-in user. */
@ExtendWith(MockitoExtension.class)
class DashboardControllerTest {

    private static final Map<String, Double> FIGURES = Map.of("Bitcoin", 100.0);

    @Mock
    private DashboardService dashboardService;

    @InjectMocks
    private DashboardController controller;

    private final User user = User.builder().id(1L).email("test@example.com").build();

    @Test
    void testGetPnlSummary() {
        when(dashboardService.pnlSummary(user)).thenReturn(FIGURES);

        assertEquals(FIGURES, controller.getPnlSummary(user).getBody());
    }

    @Test
    void testGetPortfolioComposition() {
        when(dashboardService.composition(user)).thenReturn(FIGURES);

        assertEquals(FIGURES, controller.getPortfolioComposition(user).getBody());
    }

    @Test
    void testGetGroupPnl() {
        when(dashboardService.pnlByGroup(user)).thenReturn(FIGURES);

        assertEquals(FIGURES, controller.getGroupPnl(user).getBody());
    }

    @Test
    void testGetPnlByAsset() {
        when(dashboardService.pnlByAsset(user)).thenReturn(FIGURES);

        assertEquals(FIGURES, controller.getPnlByAsset(user).getBody());
    }

    @Test
    void testGetPortfolioValues() {
        when(dashboardService.values(user)).thenReturn(FIGURES);

        assertEquals(FIGURES, controller.getPortfolioValues(user).getBody());
    }
}
