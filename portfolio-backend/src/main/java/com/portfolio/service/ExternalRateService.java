package com.portfolio.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.NavigableMap;

/** The ECB reference rates: for each day, how much of each currency one euro was worth. */
public interface ExternalRateService {
    /** The first day the ECB has rates for. */
    LocalDate FIRST_DAY = LocalDate.of(1999, 1, 4);

    /** The last 90 days, a small download. */
    NavigableMap<LocalDate, Map<String, BigDecimal>> recentRates() throws IOException, InterruptedException;

    /** Every day since {@link #FIRST_DAY}, about 8 MB. */
    NavigableMap<LocalDate, Map<String, BigDecimal>> allRates() throws IOException, InterruptedException;
}
