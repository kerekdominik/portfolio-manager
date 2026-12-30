package com.portfolio.dto;

import com.portfolio.entity.enums.MainCurrency;
import jakarta.validation.constraints.NotNull;

public record MainCurrencyRequestDto(@NotNull(message = "Currency is required") MainCurrency currency) {
}
