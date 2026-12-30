package com.portfolio.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/** An ECB reference rate: how much of the currency one euro was worth on that day. */
@Entity
@Getter
@NoArgsConstructor
@Table(name = "exchange_rate")
public class ExchangeRate {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "rate_day", nullable = false)
    private LocalDate day;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, precision = 20, scale = 8)
    private BigDecimal rate;

    public ExchangeRate(LocalDate day, String currency, BigDecimal rate) {
        this.day = day;
        this.currency = currency;
        this.rate = rate;
    }
}
