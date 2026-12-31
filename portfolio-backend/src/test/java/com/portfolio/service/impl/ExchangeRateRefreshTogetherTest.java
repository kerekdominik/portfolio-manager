package com.portfolio.service.impl;

import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.ExchangeRateRepository;
import com.portfolio.repository.PortfolioAssetRepository;
import com.portfolio.service.ExternalRateService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The refresh of every hour and the one after an upload can start at the same moment. */
class ExchangeRateRefreshTogetherTest {

    @Test
    void testTwoRefreshesDoNotStoreTheSameDayTwice() throws Exception {
        ExchangeRateRepository rates = mock(ExchangeRateRepository.class);
        ExternalRateService ecb = mock(ExternalRateService.class);
        LocalDate day = LocalDate.now().minusDays(1);
        Set<LocalDate> stored = ConcurrentHashMap.newKeySet();
        CountDownLatch bothAsk = new CountDownLatch(2);
        when(rates.findDays()).thenAnswer(call -> Set.copyOf(stored));
        when(rates.saveAll(argThat(added -> added != null && added.iterator().hasNext()))).thenAnswer(call -> {
            stored.add(day);
            return List.of();
        });
        TreeMap<LocalDate, Map<String, BigDecimal>> published = new TreeMap<>(Map.of(day, Map.of("HUF", BigDecimal.TEN)));
        when(ecb.allRates()).thenAnswer(call -> {
            // only one gets here, unless they run at the same time
            bothAsk.countDown();
            bothAsk.await(300, TimeUnit.MILLISECONDS);
            return published;
        });
        when(ecb.recentRates()).thenReturn(published);
        ExchangeRateService service = new ExchangeRateService(rates, mock(PortfolioAssetRepository.class),
                mock(BankTransactionRepository.class), ecb, Clock.systemDefaultZone());

        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            Callable<Void> refresh = () -> {
                service.refresh();
                return null;
            };
            for (Future<Void> done : threads.invokeAll(List.of(refresh, refresh))) {
                done.get();
            }
        } finally {
            threads.shutdownNow();
        }

        verify(rates, times(1)).saveAll(argThat(added -> added.iterator().hasNext()));
        assertEquals(Set.of(day), stored);
        verify(ecb, times(1)).allRates();
    }
}
