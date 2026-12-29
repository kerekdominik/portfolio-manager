package com.portfolio.service.impl;

import com.portfolio.service.ExternalCryptoService;
import com.portfolio.service.ExternalStockService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Downloads the coin and stock lists in the background, right after startup and then regularly, so that a slow or
 * unreachable provider never holds up the application. After a failure the stored lists stay as they are.
 */
@Slf4j
@Component
@EnableScheduling
@ConditionalOnProperty(name = "app.list-refresh.enabled", matchIfMissing = true)
@RequiredArgsConstructor
public class AssetListRefreshJob {

    private final ExternalCryptoService cryptos;
    private final ExternalStockService stocks;

    @FunctionalInterface
    private interface Download {
        void run() throws IOException, InterruptedException;
    }

    @Scheduled(fixedDelayString = "${app.list-refresh.interval:PT12H}")
    public void refresh() {
        try {
            attempt("coin", cryptos::refreshCryptoList);
            attempt("stock", stocks::fetchAllStocks);
        } catch (InterruptedException e) {
            // the application is shutting down
            Thread.currentThread().interrupt();
        }
    }

    private void attempt(String list, Download download) throws InterruptedException {
        try {
            download.run();
        } catch (IOException | RuntimeException e) {
            log.warn("Could not refresh the {} list, keeping the stored one", list, e);
        }
    }
}
