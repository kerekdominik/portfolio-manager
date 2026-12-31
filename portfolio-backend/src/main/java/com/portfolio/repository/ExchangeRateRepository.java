package com.portfolio.repository;

import com.portfolio.entity.ExchangeRate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface ExchangeRateRepository extends JpaRepository<ExchangeRate, Long> {
    Optional<ExchangeRate> findFirstByCurrencyAndDayLessThanEqualOrderByDayDesc(String currency, LocalDate day);

    List<ExchangeRate> findByCurrencyInAndDayBetween(Collection<String> currencies, LocalDate from, LocalDate to);

    @Query("select distinct r.day from ExchangeRate r")
    Set<LocalDate> findDays();
}
