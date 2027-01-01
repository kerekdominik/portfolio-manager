package com.portfolio.service.impl;

import com.portfolio.service.impl.ExchangeRateService.Rates;

import java.math.BigDecimal;
import java.time.LocalDate;

/** @param currency the main currency */
record MainCurrencyRates(Rates rates, String currency) {

    /** @return null if the amount or the rate of that day is not known */
    BigDecimal converted(BigDecimal amount, String from, LocalDate day) {
        if (amount == null || amount.signum() == 0) {
            return amount;
        }
        return rates.rate(from, currency, day).map(rate -> amount.multiply(rate.rate())).orElse(null);
    }
}
