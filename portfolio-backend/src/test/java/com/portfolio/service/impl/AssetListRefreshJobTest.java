package com.portfolio.service.impl;

import com.portfolio.service.ExternalCryptoService;
import com.portfolio.service.ExternalStockService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AssetListRefreshJobTest {

    @Mock
    private ExternalCryptoService cryptos;

    @Mock
    private ExternalStockService stocks;

    @InjectMocks
    private AssetListRefreshJob job;

    @Test
    void refreshesBothLists() throws Exception {
        job.refresh();

        verify(cryptos).refreshCryptoList();
        verify(stocks).fetchAllStocks();
    }

    @Test
    void aFailingProviderDoesNotStopTheOtherList() throws Exception {
        doThrow(new IOException("down")).when(cryptos).refreshCryptoList();
        doThrow(new IllegalStateException("broken")).when(stocks).fetchAllStocks();

        assertDoesNotThrow(job::refresh);

        verify(stocks).fetchAllStocks();
    }

    @Test
    void anInterruptIsKept() throws Exception {
        doThrow(new InterruptedException()).when(cryptos).refreshCryptoList();

        job.refresh();

        assertTrue(Thread.interrupted());
        verifyNoInteractions(stocks);
    }
}
