package com.portfolio.service.impl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ExchangeRateRefreshJobTest {

    @Mock
    private ExchangeRateService rates;
    @InjectMocks
    private ExchangeRateRefreshJob job;

    @Test
    void refreshesTheRates() throws Exception {
        job.refresh();

        verify(rates).refresh();
    }

    @Test
    void anUnreachableEcbDoesNotStopTheSchedule() throws Exception {
        doThrow(new IOException("down")).when(rates).refresh();
        assertDoesNotThrow(job::refresh);

        doThrow(new IllegalStateException("broken")).when(rates).refresh();
        assertDoesNotThrow(job::refresh);
    }

    @Test
    void anInterruptIsKept() throws Exception {
        doThrow(new InterruptedException()).when(rates).refresh();

        job.refresh();

        assertTrue(Thread.interrupted());
    }
}
