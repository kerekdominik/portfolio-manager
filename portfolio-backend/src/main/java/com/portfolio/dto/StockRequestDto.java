package com.portfolio.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;

import java.time.LocalDate;

@Data
public class StockRequestDto {
    private String symbol;
    private String name;
    private String exchange;
    @NotNull(message = "Quantity is required")
    @Positive(message = "Quantity must be more than 0")
    @DecimalMax(value = "1e20", inclusive = false, message = "Quantity is too large")
    private Double quantity;
    /** 0 is fine: some coins are given away. */
    @NotNull(message = "Price is required")
    @PositiveOrZero(message = "Price cannot be negative")
    @DecimalMax(value = "1e20", inclusive = false, message = "Price is too large")
    private Double price;
    @PastOrPresent(message = "Purchase date cannot be in the future")
    private LocalDate purchaseDate;
    private Long groupId;
    /** Whether the money came from a bank account that is not in the app. Not if it is missing. */
    private Boolean paidFromOutside;
}
