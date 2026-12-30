package com.portfolio.dto;

import com.portfolio.entity.enums.MainCurrency;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * @param usdRate what one US dollar is worth in the main currency, null while no rate is stored
 * @param rateDay the day that rate is from, null without a rate
 */
public record MainCurrencyResponseDto(MainCurrency currency, BigDecimal usdRate, LocalDate rateDay) {
}
