package com.portfolio.service.impl;

import com.portfolio.entity.ExchangeRate;
import com.portfolio.repository.ExchangeRateRepository;
import com.portfolio.repository.PortfolioAssetRepository;
import com.portfolio.service.ExternalRateService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;

/** The stored ECB reference rates, back to the earliest purchase. */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExchangeRateService {

    /** The ECB gives every rate to the euro, so the euro itself has none. */
    private static final String EURO = "EUR";
    /** A little less than the 90 days of the small file, so that no day is missed. */
    private static final int RECENT_DAYS = 85;

    private final ExchangeRateRepository rates;
    private final PortfolioAssetRepository holdings;
    private final ExternalRateService ecb;
    private final Clock clock;

    /**
     * @param rate what one unit of the first currency is worth in the second
     * @param day  the day the rate is from, which can be earlier than the day asked for
     */
    public record DayRate(BigDecimal rate, LocalDate day) {
    }

    /** Stores the days that are missing. The whole history is downloaded only when the small file is not enough. */
    public void refresh() throws IOException, InterruptedException {
        LocalDate today = LocalDate.now(clock);
        LocalDate from = holdings.findEarliestPurchaseDate().filter(day -> day.isBefore(today)).orElse(today);
        TreeSet<LocalDate> stored = new TreeSet<>(rates.findDays());
        NavigableMap<LocalDate, Map<String, BigDecimal>> published =
                reachesBackTo(from, stored) && stored.last().isAfter(today.minusDays(RECENT_DAYS))
                        ? ecb.recentRates() : ecb.allRates();

        // also what was missed since the newest stored day, so that the history never has a gap
        LocalDate needed = stored.isEmpty() || from.isBefore(stored.last()) ? from : stored.last();
        // that day may have no rate, then the last earlier one is needed
        LocalDate start = Objects.requireNonNullElse(published.floorKey(needed), published.firstKey());
        List<ExchangeRate> missing = published.tailMap(start, true).entrySet().stream()
                .filter(day -> !stored.contains(day.getKey()))
                .flatMap(day -> day.getValue().entrySet().stream()
                        .map(rate -> new ExchangeRate(day.getKey(), rate.getKey(), rate.getValue())))
                .toList();
        rates.saveAll(missing);
        log.info("Stored {} new exchange rates, the newest are from {}", missing.size(), published.lastKey());
    }

    private static boolean reachesBackTo(LocalDate from, TreeSet<LocalDate> stored) {
        return stored.floor(from) != null || stored.contains(ExternalRateService.FIRST_DAY);
    }

    /** @return the rate of that day or the last earlier one, empty if none is stored */
    public Optional<DayRate> rate(String from, String to, LocalDate day) {
        if (from.equals(to)) {
            return Optional.of(new DayRate(BigDecimal.ONE, day));
        }
        return perEuro(from, day).flatMap(source -> perEuro(to, day).map(target -> new DayRate(
                target.rate().divide(source.rate(), MathContext.DECIMAL64),
                source.day().isBefore(target.day()) ? source.day() : target.day())));
    }

    /** How much of the currency one euro is worth. */
    private Optional<DayRate> perEuro(String currency, LocalDate day) {
        if (EURO.equals(currency)) {
            return Optional.of(new DayRate(BigDecimal.ONE, day));
        }
        return rates.findFirstByCurrencyAndDayLessThanEqualOrderByDayDesc(currency, day)
                .map(stored -> new DayRate(stored.getRate(), stored.getDay()));
    }
}
