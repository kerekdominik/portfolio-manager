package com.portfolio.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.io.IOException;

/**
 * Fetches the ECB rates in the background: right after startup, then regularly, so that a failed download is soon repeated,
 * and after each upload, because its transactions can be older than the stored rates.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.rate-refresh.enabled", matchIfMissing = true)
@RequiredArgsConstructor
public class ExchangeRateRefreshJob {

    private final ExchangeRateService rates;

    /** Only once the upload is committed, and on another thread, so that the user does not wait for the ECB. */
    @Async
    @TransactionalEventListener(StatementSavedEvent.class)
    public void refreshAfterUpload() {
        refresh();
    }

    @Scheduled(fixedDelayString = "${app.rate-refresh.interval:PT1H}")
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
