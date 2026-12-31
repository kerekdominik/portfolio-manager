package com.portfolio;

import com.portfolio.repository.ExchangeRateRepository;
import com.portfolio.service.ExternalRateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.scheduling.config.TaskExecutionOutcome.Status;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/** The rates of older transactions are fetched as soon as these are uploaded. Only the ECB is replaced. */
@TestPropertySource(properties = {"spring.datasource.url=jdbc:h2:mem:ratesafterupload", "app.rate-refresh.enabled=true"})
class RatesAfterUploadApiTest extends StatementApiSupport {

    private static final int WAIT_MS = 20_000;
    private static final LocalDate RATE_DAY = LocalDate.of(2020, 1, 2);
    private static final String JANUARY = "/api/cashflow?from=2020-01-01&to=2020-01-31";
    private static final String COFFEE_IN_EUROS =
            "Card Payment,Current,2020-01-03 08:00:00,2020-01-03 09:00:00,Bean Cafe,-10.00,0.00,EUR,COMPLETED,90.00\n";
    private static final String EUROS = "[{\"currency\":\"EUR\",\"newName\":\"Euros\",\"joint\":false}]";

    @MockitoBean
    private ExternalRateService ecb;
    @Autowired
    private ExchangeRateRepository rates;
    @Autowired
    private ScheduledTaskHolder scheduled;

    @BeforeEach
    void setUp() throws Exception {
        waitUntil(this::isRefreshedAtStartup);
        clearInvocations(ecb);
        rates.deleteAll();
    }

    /** Otherwise it could be taken for the refresh after the upload. */
    private boolean isRefreshedAtStartup() {
        return scheduled.getScheduledTasks().stream().map(ScheduledTask::getTask)
                .filter(task -> task.toString().contains("ExchangeRateRefreshJob"))
                .anyMatch(task -> task.getLastExecutionOutcome().status() == Status.SUCCESS);
    }

    private static void waitUntil(BooleanSupplier done) throws InterruptedException {
        long end = System.currentTimeMillis() + WAIT_MS;
        while (!done.getAsBoolean() && System.currentTimeMillis() < end) {
            TimeUnit.MILLISECONDS.sleep(50);
        }
        assertTrue(done.getAsBoolean());
    }

    private int upload(String token) throws Exception {
        long category = StreamSupport.stream(get("/api/categories", token).spliterator(), false)
                .filter(one -> one.path("standard").asText().equals("EATING_OUT")).findFirst().orElseThrow().path("id").asLong();
        return upload("/api/statements", HEADER + COFFEE_IN_EUROS, EUROS, "[{\"row\":0,\"categoryId\":" + category + "}]", token).statusCode();
    }

    @Test
    void anUploadFetchesTheMissingRatesWithoutWaitingForThem() throws Exception {
        String token = signUp();
        CountDownLatch answered = new CountDownLatch(1);
        doAnswer(call -> {
            answered.await(WAIT_MS, TimeUnit.MILLISECONDS);
            return new TreeMap<>(Map.of(RATE_DAY, Map.of("HUF", new BigDecimal("330"))));
        }).when(ecb).allRates();

        assertEquals(200, upload(token));
        assertEquals(1, get(JANUARY, token).path("withoutRate").asInt());

        answered.countDown();
        waitUntil(() -> rates.count() > 0);
        assertEquals(0, get(JANUARY, token).path("withoutRate").asInt());
        assertEquals(3_300, get(JANUARY, token).path("moneyOut").asDouble());
    }

    @Test
    void anUploadSucceedsWhenTheEcbCannotBeReached() throws Exception {
        String token = signUp();
        doThrow(new IOException("down")).when(ecb).allRates();

        assertEquals(200, upload(token));

        verify(ecb, timeout(WAIT_MS)).allRates();
        assertEquals(1, get(JANUARY, token).path("withoutRate").asInt());

        // the same file again adds nothing, so there is nothing to fetch
        clearInvocations(ecb);
        String again = "[{\"currency\":\"EUR\",\"accountId\":" + onlyAccount(token) + "}]";
        assertEquals(0, save(HEADER + COFFEE_IN_EUROS, again, token));
        verify(ecb, after(500).never()).allRates();
    }
}
