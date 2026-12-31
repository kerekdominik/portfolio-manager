package com.portfolio;

import com.portfolio.dto.external.api.crypto.CurrentCryptoResponse;
import com.portfolio.dto.external.api.stock.StockQuote;
import com.portfolio.entity.HoldingSnapshot;
import com.portfolio.entity.Portfolio;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.User;
import com.portfolio.entity.asset.CommonAsset;
import com.portfolio.entity.asset.Crypto;
import com.portfolio.entity.asset.Stock;
import com.portfolio.exception.ExternalApiException;
import com.portfolio.exception.RateLimitException;
import com.portfolio.repository.HoldingSnapshotRepository;
import com.portfolio.repository.PortfolioAssetRepository;
import com.portfolio.repository.PortfolioRepository;
import com.portfolio.repository.UserRepository;
import com.portfolio.service.ExternalCryptoService;
import com.portfolio.service.ExternalStockService;
import com.portfolio.service.impl.HoldingSnapshotJob;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The nightly job on a real database; only the price providers and the clock are replaced. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=jdbc:h2:mem:snapshots",
        "app.holding-snapshot.cron=0 0 0 29 2 *",
        "jwt.secret.key=dGVzdC1vbmx5LXNpZ25pbmcta2V5LXRlc3Qtb25seS1zaWduaW5nLWtleS10ZXN0LW9ubHktc2lnbmluZy1rZXktdGVzdC1vbmx5LXNpZ25pbmcta2V5LQ==",
        "spring.security.oauth2.client.registration.google.client-id=test",
        "spring.security.oauth2.client.registration.google.client-secret=test"
})
@ActiveProfiles("test")
class HoldingSnapshotJobTest {

    private static final LocalDate FRIDAY = LocalDate.of(2027, 1, 8);
    private static final LocalDate MONDAY = LocalDate.of(2027, 1, 11);
    private static final LocalDate TUESDAY = MONDAY.plusDays(1);

    @Autowired
    private HoldingSnapshotJob job;
    @Autowired
    private HoldingSnapshotRepository snapshots;
    @Autowired
    private PortfolioAssetRepository holdings;
    @Autowired
    private PortfolioRepository portfolios;
    @Autowired
    private UserRepository users;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private ScheduledTaskHolder scheduledTasks;

    @MockitoBean
    private Clock clock;
    @MockitoBean
    private ExternalStockService stocks;
    @MockitoBean
    private ExternalCryptoService cryptos;

    @BeforeEach
    void setUp() {
        snapshots.deleteAll();
        holdings.deleteAll();
        transaction.executeWithoutResult(status -> entityManager.createQuery("delete from AssetPrice").executeUpdate());
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
        when(stocks.isConfigured()).thenReturn(true);
        itIs(MONDAY);
    }

    private void itIs(LocalDate day) {
        when(clock.instant()).thenReturn(Instant.parse(day + "T23:30:00Z"));
    }

    private User user() {
        User user = users.save(User.builder().email(UUID.randomUUID() + "@example.com").build());
        Portfolio portfolio = new Portfolio();
        portfolio.setUser(user);
        portfolios.save(portfolio);
        return user;
    }

    private PortfolioAsset holding(User user, CommonAsset asset, double quantity) {
        transaction.executeWithoutResult(status -> entityManager.persist(asset));
        PortfolioAsset holding = new PortfolioAsset();
        holding.setPortfolio(portfolios.findByUser(user).orElseThrow());
        holding.setAsset(asset);
        holding.setQuantity(quantity);
        return holdings.save(holding);
    }

    private static Stock apple() {
        return new Stock("AAPL", "Apple", "NASDAQ");
    }

    private List<HoldingSnapshot> savedDays(PortfolioAsset holding) {
        return snapshots.findAll().stream().filter(row -> row.getHoldingId().equals(holding.getId())).toList();
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    @Test
    void everyHoldingOfEveryUserIsSavedAndASharedStockIsAskedForOnce() throws Exception {
        when(stocks.getCurrentStockPriceInUSD("AAPL")).thenReturn(new StockQuote(231.07, FRIDAY));
        User anna = user();
        User bela = user();
        PortfolioAsset annas = holding(anna, apple(), 0.1);
        PortfolioAsset belas = holding(bela, apple(), 3);

        job.run();

        HoldingSnapshot saved = savedDays(annas).get(0);
        assertEquals(anna.getId(), saved.getUser().getId());
        assertEquals(annas.getAsset().getId(), saved.getAsset().getId());
        assertEquals(MONDAY, saved.getDay());
        assertAmount("0.1", saved.getQuantity());
        assertAmount("231.07", saved.getPrice());
        assertEquals("USD", saved.getPriceCurrency());
        assertEquals(FRIDAY, saved.getPriceDate(), "the day it was traded, not the day it was looked up");
        assertAmount("3", savedDays(belas).get(0).getQuantity());
        assertEquals(2, snapshots.count());
        verify(stocks, times(1)).getCurrentStockPriceInUSD("AAPL");
    }

    @Test
    void runningTwiceOnOneDayLeavesOneRowWithTheLatestState() throws Exception {
        when(stocks.getCurrentStockPriceInUSD("AAPL")).thenReturn(new StockQuote(231.07, FRIDAY));
        PortfolioAsset apples = holding(user(), apple(), 1);

        job.run();
        apples.setQuantity(2);
        holdings.save(apples);
        job.run();

        assertEquals(1, savedDays(apples).size());
        assertAmount("2", savedDays(apples).get(0).getQuantity());

        itIs(TUESDAY);
        job.run();

        assertEquals(List.of(MONDAY, TUESDAY), savedDays(apples).stream().map(HoldingSnapshot::getDay).sorted().toList());
    }

    @Test
    void withoutANewPriceTheLastKnownOneIsSavedWithItsOwnDate() throws Exception {
        when(stocks.getCurrentStockPriceInUSD("AAPL")).thenReturn(new StockQuote(231.07, FRIDAY))
                .thenThrow(new RateLimitException("25 a day"));
        PortfolioAsset apples = holding(user(), apple(), 1);
        job.run();

        itIs(TUESDAY);
        job.run();

        HoldingSnapshot tuesday = savedDays(apples).stream().filter(row -> row.getDay().equals(TUESDAY)).findFirst().orElseThrow();
        assertAmount("231.07", tuesday.getPrice());
        assertEquals(FRIDAY, tuesday.getPriceDate());
    }

    @Test
    void aHoldingThatNeverHadAPriceIsSavedWithoutOne() throws Exception {
        when(stocks.getCurrentStockPriceInUSD("AAPL")).thenThrow(new ExternalApiException("no data"));
        PortfolioAsset apples = holding(user(), apple(), 1);

        job.run();

        HoldingSnapshot saved = savedDays(apples).get(0);
        assertAmount("1", saved.getQuantity());
        assertNull(saved.getPrice());
        assertNull(saved.getPriceCurrency());
        assertNull(saved.getPriceDate());
    }

    @Test
    void aHoldingThatCannotBeSavedDoesNotStopTheRest() throws Exception {
        when(stocks.getCurrentStockPriceInUSD("AAPL")).thenReturn(new StockQuote(231.07, FRIDAY));
        PortfolioAsset tooMany = holding(user(), apple(), 1e30);
        PortfolioAsset apples = holding(user(), apple(), 1);

        job.run();

        assertEquals(0, savedDays(tooMany).size());
        assertEquals(1, savedDays(apples).size());
    }

    @Test
    void aPriceLookupThatBreaksDoesNotStopTheOtherKindOfAsset() throws Exception {
        when(cryptos.getCryptoPriceInUsd("bitcoin")).thenReturn(
                new CurrentCryptoResponse(Map.of("bitcoin", Map.of("usd", 0.00000823))));
        PortfolioAsset broken = holding(user(), apple(), 1);
        when(stocks.isConfigured()).thenThrow(new IllegalStateException("broken"));
        PortfolioAsset coins = holding(user(), new Crypto("bitcoin", "Bitcoin", "btc"), 0.12345678);

        job.run();

        assertEquals(0, savedDays(broken).size(), "a price that may exist must not be saved as missing");
        assertAmount("0.12345678", savedDays(coins).get(0).getQuantity());
        assertAmount("0.00000823", savedDays(coins).get(0).getPrice());
        assertEquals(MONDAY, savedDays(coins).get(0).getPriceDate());
    }

    @Test
    void deletingAHoldingKeepsItsSavedDays() throws Exception {
        when(stocks.getCurrentStockPriceInUSD("AAPL")).thenReturn(new StockQuote(231.07, FRIDAY));
        PortfolioAsset apples = holding(user(), apple(), 1);
        job.run();

        holdings.delete(apples);
        itIs(TUESDAY);
        job.run();

        assertEquals(List.of(MONDAY), savedDays(apples).stream().map(HoldingSnapshot::getDay).toList());
    }

    @Test
    void whatIsSoldWhileThePricesAreLookedUpIsNotSavedAsHeld() throws Exception {
        PortfolioAsset lowered = holding(user(), apple(), 10);
        PortfolioAsset gone = holding(user(), apple(), 10);
        when(stocks.getCurrentStockPriceInUSD("AAPL")).thenAnswer(lookup -> {
            lowered.setQuantity(7);
            holdings.save(lowered);
            holdings.delete(gone);
            return new StockQuote(231.07, FRIDAY);
        });

        job.run();

        assertAmount("7", savedDays(lowered).get(0).getQuantity());
        assertEquals(0, savedDays(gone).size());
    }

    @Test
    void theJobIsScheduled() {
        assertTrue(scheduledTasks.getScheduledTasks().stream()
                .anyMatch(task -> task.toString().contains("HoldingSnapshotJob.run")));
    }
}
