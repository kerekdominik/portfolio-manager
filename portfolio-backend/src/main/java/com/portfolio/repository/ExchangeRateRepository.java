package com.portfolio.repository;

import com.portfolio.entity.ExchangeRate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;

public interface ExchangeRateRepository extends JpaRepository<ExchangeRate, Long> {
    Optional<ExchangeRate> findFirstByCurrencyAndDayLessThanEqualOrderByDayDesc(String currency, LocalDate day);

    @Query("select distinct r.day from ExchangeRate r")
    Set<LocalDate> findDays();
}
