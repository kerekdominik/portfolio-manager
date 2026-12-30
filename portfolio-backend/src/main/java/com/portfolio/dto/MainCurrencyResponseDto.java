package com.portfolio.dto;

import com.portfolio.entity.enums.MainCurrency;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/**
 * @param usdRate what one US dollar is worth in the main currency, null while no rate is stored
 * @param rateDay the day that rate is from, null without a rate
 * @param purchaseRates the same rate on each day the user bought something, null if none is stored for that day or before
 */
public record MainCurrencyResponseDto(MainCurrency currency, BigDecimal usdRate, LocalDate rateDay,
                                      Map<LocalDate, BigDecimal> purchaseRates) {
}
