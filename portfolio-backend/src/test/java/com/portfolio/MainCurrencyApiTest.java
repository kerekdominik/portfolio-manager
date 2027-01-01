package com.portfolio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.portfolio.entity.ExchangeRate;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.User;
import com.portfolio.entity.asset.Stock;
import com.portfolio.repository.ExchangeRateRepository;
import com.portfolio.repository.PortfolioAssetRepository;
import com.portfolio.repository.PortfolioRepository;
import com.portfolio.repository.StockRepository;
import com.portfolio.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The main currency of a user over real HTTP. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:currency",
        "jwt.secret.key=dGVzdC1vbmx5LXNpZ25pbmcta2V5LXRlc3Qtb25seS1zaWduaW5nLWtleS10ZXN0LW9ubHktc2lnbmluZy1rZXktdGVzdC1vbmx5LXNpZ25pbmcta2V5LQ==",
        "spring.security.oauth2.client.registration.google.client-id=test",
        "spring.security.oauth2.client.registration.google.client-secret=test"
})
@ActiveProfiles("test")
class MainCurrencyApiTest {

    private static final LocalDate RATE_DAY = LocalDate.of(2020, 1, 2);

    @LocalServerPort
    private int port;
    @Autowired
    private ExchangeRateRepository rates;
    @Autowired
    private UserRepository users;
    @Autowired
    private PortfolioRepository portfolios;
    @Autowired
    private PortfolioAssetRepository holdings;
    @Autowired
    private StockRepository stocks;

    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void setUp() {
        rates.deleteAll();
    }

    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String signUp() throws Exception {
        return json.readTree(send("POST", "/api/auth/register", """
                {"username":"someone","email":"%s@example.com","password":"Secret123!","firstName":"A","lastName":"B"}"""
                .formatted(UUID.randomUUID()), null).body()).path("token").asText();
    }

    private JsonNode current(String token) throws Exception {
        return json.readTree(send("GET", "/api/user/me/currency", "", token).body());
    }

    private void storeRates() {
        rates.save(new ExchangeRate(RATE_DAY, "USD", new BigDecimal("1.25")));
        rates.save(new ExchangeRate(RATE_DAY, "HUF", new BigDecimal("365")));
    }

    @Test
    void aNewUserStartsWithForintsAtTheLastKnownRate() throws Exception {
        storeRates();

        JsonNode current = current(signUp());

        assertEquals("HUF", current.path("currency").asText());
        assertEquals(292.0, current.path("usdRate").asDouble());
        assertEquals("2020-01-02", current.path("rateDay").asText());
    }

    @Test
    void theChoiceIsKeptPerUser() throws Exception {
        storeRates();
        String anna = signUp();
        String bela = signUp();

        HttpResponse<String> changed = send("PUT", "/api/user/me/currency", "{\"currency\":\"EUR\"}", anna);

        assertEquals(200, changed.statusCode());
        assertEquals(0.8, json.readTree(changed.body()).path("usdRate").asDouble());
        assertEquals("EUR", current(anna).path("currency").asText());
        assertEquals("HUF", current(bela).path("currency").asText());
    }

    @Test
    void withoutAnyStoredRateTheRateIsMissingRatherThanWrong() throws Exception {
        JsonNode current = current(signUp());

        assertEquals("HUF", current.path("currency").asText());
        assertTrue(current.path("usdRate").isNull());
        assertTrue(current.path("rateDay").isNull());
    }

    private void buyOn(LocalDate day) {
        User user = users.findAll().stream().max(Comparator.comparing(User::getId)).orElseThrow();
        Stock stock = stocks.save(new Stock("AAPL", "Apple", "NASDAQ"));
        holdings.save(new PortfolioAsset(null, portfolios.findByUser(user).orElseThrow(), stock, null, 1, day, 100, 110, false));
    }

    @Test
    void everyPurchaseDayComesWithItsOwnRate() throws Exception {
        storeRates();
        rates.save(new ExchangeRate(LocalDate.of(2020, 1, 6), "USD", new BigDecimal("1")));
        rates.save(new ExchangeRate(LocalDate.of(2020, 1, 6), "HUF", new BigDecimal("400")));
        String someoneElse = signUp();
        String token = signUp();
        buyOn(LocalDate.of(2020, 1, 1));
        buyOn(LocalDate.of(2020, 1, 5));
        buyOn(LocalDate.of(2020, 1, 5));
        buyOn(LocalDate.of(2020, 1, 6));

        JsonNode purchaseRates = current(token).path("purchaseRates");

        assertEquals(3, purchaseRates.size());
        assertTrue(purchaseRates.has("2020-01-01") && purchaseRates.path("2020-01-01").isNull());
        assertEquals(292.0, purchaseRates.path("2020-01-05").asDouble());
        assertEquals(400.0, purchaseRates.path("2020-01-06").asDouble());
        assertEquals(0, current(someoneElse).path("purchaseRates").size());
    }

    @Test
    void anUnknownOrMissingCurrencyIsRefused() throws Exception {
        String token = signUp();

        assertEquals(400, send("PUT", "/api/user/me/currency", "{\"currency\":\"XXX\"}", token).statusCode());
        HttpResponse<String> missing = send("PUT", "/api/user/me/currency", "{}", token);
        assertEquals(400, missing.statusCode());
        assertEquals("Currency is required", json.readTree(missing.body()).path("error").asText());
        assertEquals(401, send("GET", "/api/user/me/currency", "", null).statusCode());
        assertEquals("HUF", current(token).path("currency").asText());
    }
}
