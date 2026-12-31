package com.portfolio;

import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.ExchangeRate;
import com.portfolio.entity.Portfolio;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.Bank;
import com.portfolio.entity.enums.TransactionKind;
import com.portfolio.entity.asset.Stock;
import com.portfolio.repository.ExchangeRateRepository;
import com.portfolio.service.ExternalRateService;
import com.portfolio.service.impl.ExchangeRateService;
import com.portfolio.service.impl.ExchangeRateService.DayRate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The stored rates on a real database; only the ECB and the clock are replaced. */
@DataJpaTest
@Import(ExchangeRateService.class)
@ActiveProfiles("test")
class ExchangeRateServiceTest {

    private static final LocalDate THURSDAY = LocalDate.of(2027, 1, 7);
    private static final LocalDate FRIDAY = LocalDate.of(2027, 1, 8);
    private static final LocalDate SUNDAY = LocalDate.of(2027, 1, 10);

    @Autowired
    private ExchangeRateService service;
    @Autowired
    private ExchangeRateRepository rates;
    @Autowired
    private TestEntityManager db;

    @MockitoBean
    private ExternalRateService ecb;
    @MockitoBean
    private Clock clock;

    @BeforeEach
    void setUp() {
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
        when(clock.instant()).thenReturn(Instant.parse(SUNDAY + "T12:00:00Z"));
    }

    private static Map<String, BigDecimal> day(String usd, String huf) {
        return Map.of("USD", new BigDecimal(usd), "HUF", new BigDecimal(huf));
    }

    private static NavigableMap<LocalDate, Map<String, BigDecimal>> file(Map<LocalDate, Map<String, BigDecimal>> days) {
        return new TreeMap<>(days);
    }

    private void purchase(LocalDate day) {
        User user = db.persist(User.builder().email(day + "@example.com").build());
        Portfolio portfolio = new Portfolio();
        portfolio.setUser(user);
        db.persist(portfolio);
        PortfolioAsset holding = new PortfolioAsset();
        holding.setPortfolio(portfolio);
        holding.setAsset(db.persist(new Stock("AAPL", "Apple", "NASDAQ")));
        holding.setPurchaseDate(day);
        db.persistAndFlush(holding);
    }

    private List<LocalDate> storedDays() {
        return rates.findAll().stream().map(ExchangeRate::getDay).distinct().sorted().toList();
    }

    @Test
    void theFirstRefreshStoresTheHistoryBackToTheEarliestPurchase() throws Exception {
        LocalDate saturday = LocalDate.of(2024, 6, 15);
        purchase(saturday);
        when(ecb.allRates()).thenReturn(file(Map.of(
                LocalDate.of(2024, 6, 13), day("1.07", "396"),
                LocalDate.of(2024, 6, 14), day("1.08", "397"), // the last one before the purchase
                FRIDAY, day("1.06", "365"))));

        service.refresh();

        assertEquals(List.of(LocalDate.of(2024, 6, 14), FRIDAY), storedDays());
        assertEquals(LocalDate.of(2024, 6, 14), service.rate("USD", "HUF", saturday).orElseThrow().day());
    }

    @Test
    void laterRefreshesAddOnlyTheNewDaysFromTheSmallFile() throws Exception {
        when(ecb.allRates()).thenReturn(file(Map.of(THURSDAY, day("1.05", "364"))));
        service.refresh();
        when(ecb.recentRates()).thenReturn(file(Map.of(
                THURSDAY, day("1.05", "364"), FRIDAY, day("1.06", "365"))));

        service.refresh();
        service.refresh();

        assertEquals(List.of(THURSDAY, FRIDAY), storedDays());
        assertEquals(4, rates.count());
        verify(ecb).allRates();
    }

    @Test
    void anOlderPurchaseAddedLaterBringsInTheMissingHistory() throws Exception {
        when(ecb.allRates()).thenReturn(file(Map.of(
                LocalDate.of(2020, 1, 2), day("1.12", "330"), FRIDAY, day("1.06", "365"))));
        service.refresh();
        assertEquals(List.of(FRIDAY), storedDays());

        purchase(LocalDate.of(2020, 1, 3));
        service.refresh();

        assertEquals(List.of(LocalDate.of(2020, 1, 2), FRIDAY), storedDays());
    }

    @Test
    void theDaysMissedWhileTheAppWasDownAreFilledInEvenWithoutPurchases() throws Exception {
        LocalDate summer = LocalDate.of(2026, 7, 1);
        rates.save(new ExchangeRate(summer, "USD", new BigDecimal("1.10")));
        when(ecb.allRates()).thenReturn(file(Map.of(
                summer, day("1.10", "360"), LocalDate.of(2026, 9, 1), day("1.08", "362"), FRIDAY, day("1.06", "365"))));

        service.refresh();

        assertEquals(List.of(summer, LocalDate.of(2026, 9, 1), FRIDAY), storedDays());
    }

    @Test
    void aPurchaseFromBeforeTheFirstRateDoesNotAskForTheWholeHistoryEachTime() throws Exception {
        purchase(LocalDate.of(1998, 5, 5));
        when(ecb.allRates()).thenReturn(file(Map.of(LocalDate.of(1999, 1, 4), day("1.17", "251"), FRIDAY, day("1.06", "365"))));
        when(ecb.recentRates()).thenReturn(file(Map.of(FRIDAY, day("1.06", "365"))));

        service.refresh();
        service.refresh();

        verify(ecb).allRates();
        verify(ecb).recentRates();
    }

    @Test
    void anUnreachableEcbLeavesTheStoredRatesInUse() throws Exception {
        when(ecb.allRates()).thenReturn(file(Map.of(FRIDAY, day("1.06", "365"))));
        service.refresh();
        when(ecb.recentRates()).thenThrow(new IOException("down"));

        assertThrows(IOException.class, service::refresh);

        assertEquals(FRIDAY, service.rate("USD", "HUF", SUNDAY).orElseThrow().day());
    }

    @Test
    void aDayWithoutARateUsesTheLastEarlierOne() throws Exception {
        when(ecb.allRates()).thenReturn(file(Map.of(THURSDAY, day("1.00", "400"), FRIDAY, day("1.25", "365"))));
        purchase(THURSDAY);
        service.refresh();

        DayRate sunday = service.rate("USD", "HUF", SUNDAY).orElseThrow();

        assertEquals(FRIDAY, sunday.day());
        assertEquals(0, new BigDecimal("292").compareTo(sunday.rate()), "365 / 1.25");
        assertEquals(0, new BigDecimal("400").compareTo(service.rate("USD", "HUF", THURSDAY).orElseThrow().rate()));
        assertTrue(service.rate("USD", "HUF", THURSDAY.minusDays(1)).isEmpty(), "nothing earlier is known");
    }

    @Test
    void theEuroAndTheSameCurrencyNeedNoRateOfTheirOwn() throws Exception {
        assertEquals(BigDecimal.ONE, service.rate("USD", "USD", SUNDAY).orElseThrow().rate());
        assertTrue(service.rate("USD", "EUR", SUNDAY).isEmpty());
        verify(ecb, never()).recentRates();

        when(ecb.allRates()).thenReturn(file(Map.of(FRIDAY, day("1.25", "365"))));
        service.refresh();

        DayRate toEuro = service.rate("USD", "EUR", SUNDAY).orElseThrow();
        assertEquals(0, new BigDecimal("0.8").compareTo(toEuro.rate()));
        assertEquals(FRIDAY, toEuro.day());
    }

    @Test
    void theHistoryAlsoReachesBackToTheEarliestBankTransaction() throws Exception {
        LocalDate wednesday = LocalDate.of(2025, 3, 5);
        purchase(FRIDAY);
        User user = db.persist(User.builder().email("bank@example.com").build());
        BankAccount account = db.persist(new BankAccount(user, Bank.REVOLUT, "USD", "Dollars", false));
        StatementImport statement = db.persist(new StatementImport(account, Instant.EPOCH, wednesday, wednesday, 1));
        BankTransaction transaction = new BankTransaction(statement, "fingerprint");
        transaction.setKind(TransactionKind.CARD);
        transaction.setStartedAt(wednesday.atTime(8, 0));
        transaction.setCompletedAt(wednesday.atTime(9, 0));
        transaction.setAmount(BigDecimal.ONE);
        transaction.setFee(BigDecimal.ZERO);
        db.persistAndFlush(transaction);
        when(ecb.allRates()).thenReturn(file(Map.of(
                LocalDate.of(2025, 3, 4), day("1.05", "400"), wednesday, day("1.06", "401"), FRIDAY, day("1.07", "365"))));

        service.refresh();

        assertEquals(List.of(wednesday, FRIDAY), storedDays());
    }

    @Test
    void ratesLoadedTogetherAreTheSameAsTheSingleOnes() {
        rates.save(new ExchangeRate(LocalDate.of(2026, 12, 30), "USD", new BigDecimal("1.25")));
        rates.save(new ExchangeRate(LocalDate.of(2026, 12, 31), "HUF", new BigDecimal("400")));
        rates.save(new ExchangeRate(THURSDAY, "HUF", new BigDecimal("380")));

        ExchangeRateService.Rates together = service.between(Set.of("USD", "HUF", "EUR", "GBP"), LocalDate.of(2027, 1, 1), SUNDAY);

        for (LocalDate day : List.of(LocalDate.of(2027, 1, 1), THURSDAY, SUNDAY)) {
            for (String currency : List.of("USD", "EUR", "GBP", "HUF")) {
                assertEquals(service.rate(currency, "HUF", day), together.rate(currency, "HUF", day), currency + " on " + day);
            }
        }
        assertEquals(0, new BigDecimal("320").compareTo(together.rate("USD", "HUF", LocalDate.of(2027, 1, 6)).orElseThrow().rate()));
        assertTrue(together.rate("GBP", "HUF", SUNDAY).isEmpty());
    }
}
