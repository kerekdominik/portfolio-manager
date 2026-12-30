package com.portfolio.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** Fetches the ECB rates in the background, right after startup and then regularly; they change once a working day. */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.rate-refresh.enabled", matchIfMissing = true)
@RequiredArgsConstructor
public class ExchangeRateRefreshJob {

    private final ExchangeRateService rates;

    @Scheduled(fixedDelayString = "${app.rate-refresh.interval:PT6H}")
    public void refresh() {
        try {
            rates.refresh();
        } catch (InterruptedException e) {
            // the application is shutting down
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            log.warn("Could not refresh the exchange rates, keeping the stored ones", e);
        }
    }
}
