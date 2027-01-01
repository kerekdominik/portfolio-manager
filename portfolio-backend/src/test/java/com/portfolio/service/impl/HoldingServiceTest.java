package com.portfolio.service.impl;

import com.portfolio.dto.HoldingUpdateDto;
import com.portfolio.dto.QuantityChangeDto;
import com.portfolio.entity.Group;
import com.portfolio.entity.HoldingSnapshot;
import com.portfolio.entity.ManualSale;
import com.portfolio.entity.Portfolio;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.User;
import com.portfolio.entity.asset.Stock;
import com.portfolio.entity.enums.QuantityChangeReason;
import com.portfolio.exception.ConflictException;
import com.portfolio.exception.NotFoundException;
import com.portfolio.repository.GroupRepository;
import com.portfolio.repository.HoldingSnapshotRepository;
import com.portfolio.repository.ManualSaleRepository;
import com.portfolio.repository.PortfolioAssetRepository;
import com.portfolio.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HoldingServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 1, 15);
    private static final LocalDate BOUGHT = LocalDate.of(2026, 1, 1);

    @Mock
    private UserRepository users;
    @Mock
    private PortfolioAssetRepository holdings;
    @Mock
    private GroupRepository groups;
    @Mock
    private ManualSaleRepository sales;
    @Mock
    private HoldingSnapshotRepository savedDays;

    private HoldingService service;
    private User user;
    private PortfolioAsset holding;

    @BeforeEach
    void setUp() {
        service = new HoldingService(users, holdings, groups, sales, savedDays,
                Clock.fixed(Instant.parse("2026-01-15T10:00:00Z"), ZoneOffset.UTC));
        user = User.builder().id(1L).build();
        Portfolio portfolio = new Portfolio();
        portfolio.setUser(user);
        holding = new PortfolioAsset(5L, portfolio, new Stock("AAPL", "Apple", "NASDAQ"),
                new Group("Old", user), 0.3, BOUGHT, 100, 110, false);
        lenient().when(holdings.findByIdAndPortfolioUser(5L, user)).thenReturn(Optional.of(holding));
    }

    private static HoldingUpdateDto edited(double quantity, LocalDate purchaseDate, Long group, QuantityChangeDto change) {
        return new HoldingUpdateDto(175.0, quantity, purchaseDate, group, change, null);
    }

    private static QuantityChangeDto sold(double previous, LocalDate day) {
        return new QuantityChangeDto(QuantityChangeReason.SOLD, previous, day, 120.0);
    }

    private static HoldingSnapshot saved(int day) {
        HoldingSnapshot saved = new HoldingSnapshot(5L, LocalDate.of(2026, 1, day));
        saved.setQuantity(new BigDecimal("0.3"));
        return saved;
    }

    @Test
    void aNewHoldingIsSavedWithItsGroup() {
        Group group = new Group("Tech", user);
        when(groups.findByIdAndUser(7L, user)).thenReturn(Optional.of(group));
        holding.setGroup(null);

        service.add(user, holding, 7L);

        assertSame(group, holding.getGroup());
        assertEquals(BOUGHT, holding.getPurchaseDate());
        verify(holdings).save(holding);
    }

    @Test
    void aNewHoldingWithoutADateIsBoughtToday() {
        holding.setPurchaseDate(null);

        service.add(user, holding, null);

        assertEquals(TODAY, holding.getPurchaseDate());
        assertNull(holding.getGroup());
        verify(holdings).save(holding);
    }

    @Test
    void theOtherDetailsChangeWithoutTouchingTheSavedDays() {
        service.update(user, 5L, edited(0.3, null, null, null));

        assertEquals(175.0, holding.getPriceWhenBought());
        assertEquals(TODAY, holding.getPurchaseDate());
        assertNull(holding.getGroup());
        verify(holdings).save(holding);
        verify(savedDays, never()).findByHoldingId(any());
    }

    @Test
    void theGroupIsSetWhenItIsTheUsersOwn() {
        Group group = new Group("Tech", user);
        when(groups.findByIdAndUser(7L, user)).thenReturn(Optional.of(group));

        service.update(user, 5L, edited(0.3, BOUGHT, 7L, null));

        assertSame(group, holding.getGroup());
    }

    @Test
    void theGroupOfSomeoneElseIsIgnored() {
        Group before = holding.getGroup();
        when(groups.findByIdAndUser(7L, user)).thenReturn(Optional.empty());

        service.update(user, 5L, edited(0.3, BOUGHT, 7L, null));

        assertSame(before, holding.getGroup());
    }

    @Test
    void aSaleIsTheExactDifferenceAndCountsTheLaterSales() {
        ManualSale later = new ManualSale(holding, LocalDate.of(2026, 1, 10), new BigDecimal("0.05"), BigDecimal.TEN, "USD");
        when(sales.findByHoldingId(5L)).thenReturn(List.of(later));
        List<HoldingSnapshot> days = List.of(saved(4), saved(5), saved(9), saved(10));
        when(savedDays.findByHoldingId(5L)).thenReturn(days);

        service.update(user, 5L, edited(0.1, BOUGHT, null, sold(0.3, LocalDate.of(2026, 1, 5))));

        ArgumentCaptor<ManualSale> sale = ArgumentCaptor.forClass(ManualSale.class);
        verify(sales).save(sale.capture());
        assertEquals(new BigDecimal("0.2"), sale.getValue().getQuantity());
        assertEquals(new BigDecimal("120.0"), sale.getValue().getPrice());
        assertEquals(List.of("0.3", "0.15", "0.15", "0.1"),
                days.stream().map(day -> day.getQuantity().toPlainString()).toList());
    }

    @Test
    void aHoldingWithoutAPurchaseDateCanBeSold() {
        holding.setPurchaseDate(null);

        service.remove(user, 5L, sold(0.3, BOUGHT));

        ArgumentCaptor<ManualSale> sale = ArgumentCaptor.forClass(ManualSale.class);
        verify(sales).save(sale.capture());
        assertNull(sale.getValue().getPurchaseDate());
        verify(holdings).delete(holding);
    }

    @Test
    void theHoldingIsReadOnlyOnceTheUserIsLocked() {
        service.remove(user, 5L, sold(0.3, BOUGHT));

        InOrder order = inOrder(users, holdings);
        order.verify(users).lock(1L);
        order.verify(holdings).findByIdAndPortfolioUser(5L, user);
    }

    @Test
    void nothingIsRemovedWithoutAReason() {
        assertThrows(ConflictException.class, () -> service.remove(user, 5L, null));

        verify(holdings, never()).delete(any());
    }

    @Test
    void anUnknownHoldingIsReported() {
        when(holdings.findByIdAndPortfolioUser(99L, user)).thenReturn(Optional.empty());
        HoldingUpdateDto update = edited(1, BOUGHT, null, null);

        assertThrows(NotFoundException.class, () -> service.update(user, 99L, update));
    }
}
