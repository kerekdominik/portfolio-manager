package com.portfolio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.portfolio.dto.external.api.crypto.CurrentCryptoResponse;
import com.portfolio.dto.external.api.stock.StockQuote;
import com.portfolio.entity.asset.external.CryptoListItem;
import com.portfolio.entity.asset.external.StockListItem;
import com.portfolio.repository.CryptoListRepository;
import com.portfolio.repository.PortfolioRepository;
import com.portfolio.repository.StockListRepository;
import com.portfolio.repository.UserRepository;
import com.portfolio.service.ExternalCryptoService;
import com.portfolio.service.ExternalStockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/** The answers about holdings, groups, the dashboard and the user, over real HTTP. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:holdings",
        "jwt.secret.key=dGVzdC1vbmx5LXNpZ25pbmcta2V5LXRlc3Qtb25seS1zaWduaW5nLWtleS10ZXN0LW9ubHktc2lnbmluZy1rZXktdGVzdC1vbmx5LXNpZ25pbmcta2V5LQ==",
        "spring.security.oauth2.client.registration.google.client-id=test",
        "spring.security.oauth2.client.registration.google.client-secret=test"
})
@ActiveProfiles("test")
class HoldingApiTest {

    @LocalServerPort
    private int port;
    @Autowired
    private CryptoListRepository cryptoList;
    @Autowired
    private StockListRepository stockList;
    @Autowired
    private UserRepository users;
    @Autowired
    private PortfolioRepository portfolios;

    // keep the price lookups off the network
    @MockitoBean
    private ExternalCryptoService cryptos;
    @MockitoBean
    private ExternalStockService stocks;

    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();
    private final String email = UUID.randomUUID() + "@example.com";
    private String token;

    @BeforeEach
    void signedUpWithTwoListedAssets() throws Exception {
        cryptoList.save(new CryptoListItem("bitcoin", "btc", "Bitcoin"));
        if (stockList.findBySymbol("AAPL").isEmpty()) {
            stockList.save(new StockListItem("AAPL", "Apple", "NASDAQ", "Stock", null));
        }
        when(cryptos.getCryptoPriceInUsd(any())).thenReturn(new CurrentCryptoResponse(Map.of("bitcoin", Map.of("usd", 150.0))));
        when(stocks.isConfigured()).thenReturn(true);
        when(stocks.getCurrentStockPriceInUSD("AAPL")).thenReturn(new StockQuote(110, LocalDate.of(2026, 1, 5)));
        signUp(email);
    }

    /** Whoever signed up last is the one who sends the requests. */
    private void signUp(String newEmail) throws Exception {
        token = json.readTree(send("POST", "/api/auth/register",
                "{\"username\":\"someone\",\"firstName\":\"Test\",\"lastName\":\"User\",\"email\":\"" + newEmail + "\",\"password\":\"Secret123!\"}").body())
                .get("token").asText();
    }

    private HttpResponse<String> send(String method, String path, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private void answers(int status, String expected, HttpResponse<String> response) throws Exception {
        assertEquals(status, response.statusCode(), response.body());
        assertEquals(json.readTree(expected), json.readTree(response.body()));
    }

    private JsonNode only(String path) throws Exception {
        JsonNode all = json.readTree(send("GET", path, "").body());
        assertEquals(1, all.size(), all.toString());
        return all.get(0);
    }

    @Test
    void addsAndListsACryptoInAGroup() throws Exception {
        answers(200, "{\"message\":\"Group created successfully\"}", send("POST", "/api/groups", "{\"name\":\"Long term\"}"));
        long group = only("/api/groups").get("id").asLong();

        answers(200, "{\"message\":\"Crypto added to portfolio successfully\"}", send("POST", "/api/crypto",
                "{\"id\":\"bitcoin\",\"price\":100,\"quantity\":2,\"purchaseDate\":\"2026-01-05\",\"groupId\":" + group + "}"));

        JsonNode saved = only("/api/crypto");
        assertEquals(json.readTree("{\"id\":" + saved.get("id") + ",\"coinId\":\"bitcoin\",\"name\":\"Bitcoin\",\"symbol\":\"btc\","
                + "\"quantity\":2.0,\"price\":100.0,\"originalValue\":200.0,\"currentPrice\":150.0,\"currentValue\":300.0,"
                + "\"pnl\":100.0,\"purchaseDate\":\"2026-01-05\",\"groupName\":\"Long term\",\"paidFromOutside\":false}"), saved);
        answers(200, "[]", send("GET", "/api/stock", ""));
    }

    @Test
    void addsAndListsAStock() throws Exception {
        answers(200, "{\"message\":\"Stock added to portfolio successfully\"}", send("POST", "/api/stock",
                "{\"symbol\":\"AAPL\",\"price\":100,\"quantity\":2,\"purchaseDate\":\"2026-01-05\"}"));

        JsonNode saved = only("/api/stock");
        assertEquals(json.readTree("{\"id\":" + saved.get("id") + ",\"name\":\"Apple\",\"symbol\":\"AAPL\",\"exchange\":null,"
                + "\"quantity\":2.0,\"price\":100.0,\"originalValue\":200.0,\"currentPrice\":110.0,\"currentValue\":220.0,"
                + "\"pnl\":20.0,\"purchaseDate\":\"2026-01-05\",\"groupName\":null,\"paidFromOutside\":false}"), saved);
        answers(200, "[]", send("GET", "/api/crypto", ""));
    }

    @Test
    void remembersThatAHoldingWasPaidFromABankThatIsNotInTheApp() throws Exception {
        for (String path : List.of("/api/stock", "/api/crypto")) {
            String asset = path.endsWith("stock") ? "\"symbol\":\"AAPL\"" : "\"id\":\"bitcoin\"";
            send("POST", path, "{" + asset + ",\"price\":100,\"quantity\":2,\"purchaseDate\":\"2026-01-05\",\"paidFromOutside\":true}");
            JsonNode saved = only(path);
            assertTrue(saved.get("paidFromOutside").asBoolean());

            String edited = "{\"price\":101,\"quantity\":2,\"purchaseDate\":\"2026-01-05\"%s}";
            // an older page that does not know it changes nothing
            assertEquals(200, send("PUT", path + "/" + saved.get("id"), edited.formatted("")).statusCode());
            assertTrue(only(path).get("paidFromOutside").asBoolean());
            send("PUT", path + "/" + saved.get("id"), edited.formatted(",\"paidFromOutside\":false"));
            assertFalse(only(path).get("paidFromOutside").asBoolean());
        }
    }

    @Test
    void refusesAnAssetThatIsNotListed() throws Exception {
        answers(400, "{\"error\":\"Invalid asset ID\"}",
                send("POST", "/api/crypto", "{\"id\":\"nothing\",\"price\":1,\"quantity\":1}"));
        answers(400, "{\"error\":\"Invalid stock symbol\"}",
                send("POST", "/api/stock", "{\"symbol\":\"NOTHING\",\"price\":1,\"quantity\":1}"));
    }

    @Test
    void listsTheKnownAssets() throws Exception {
        answers(200, "[{\"id\":\"bitcoin\",\"name\":\"Bitcoin\",\"symbol\":\"btc\"}]", send("GET", "/api/crypto/list", ""));
        answers(200, "[{\"symbol\":\"AAPL\",\"name\":\"Apple\",\"exchange\":\"NASDAQ\",\"assetType\":\"Stock\",\"status\":null}]",
                send("GET", "/api/stock/list", ""));
    }

    @Test
    void addsTheSameAssetTwiceAsTwoHoldings() throws Exception {
        for (String price : List.of("100", "0.1")) {
            send("POST", "/api/crypto", "{\"id\":\"bitcoin\",\"price\":" + price + ",\"quantity\":0.00000003,\"purchaseDate\":\"2026-01-05\"}");
            send("POST", "/api/stock", "{\"symbol\":\"AAPL\",\"price\":" + price + ",\"quantity\":3,\"purchaseDate\":\"2026-01-05\"}");
        }

        JsonNode coins = json.readTree(send("GET", "/api/crypto", "").body());
        answers(200, "[{\"id\":" + coins.at("/0/id") + ",\"coinId\":\"bitcoin\",\"name\":\"Bitcoin\",\"symbol\":\"btc\","
                + "\"quantity\":3.0E-8,\"price\":100.0,\"originalValue\":" + 100 * 3.0E-8 + ",\"currentPrice\":150.0,"
                + "\"currentValue\":" + 150 * 3.0E-8 + ",\"pnl\":" + (150.0 - 100) * 3.0E-8 + ",\"purchaseDate\":\"2026-01-05\",\"groupName\":null,\"paidFromOutside\":false},"
                + "{\"id\":" + coins.at("/1/id") + ",\"coinId\":\"bitcoin\",\"name\":\"Bitcoin\",\"symbol\":\"btc\","
                + "\"quantity\":3.0E-8,\"price\":0.1,\"originalValue\":" + 0.1 * 3.0E-8 + ",\"currentPrice\":150.0,"
                + "\"currentValue\":" + 150 * 3.0E-8 + ",\"pnl\":" + (150 - 0.1) * 3.0E-8 + ",\"purchaseDate\":\"2026-01-05\",\"groupName\":null,\"paidFromOutside\":false}]",
                send("GET", "/api/crypto", ""));
        assertNotEquals(coins.at("/0/id"), coins.at("/1/id"));

        JsonNode shares = json.readTree(send("GET", "/api/stock", "").body());
        answers(200, "[{\"id\":" + shares.at("/0/id") + ",\"name\":\"Apple\",\"symbol\":\"AAPL\",\"exchange\":null,"
                + "\"quantity\":3.0,\"price\":100.0,\"originalValue\":300.0,\"currentPrice\":110.0,"
                + "\"currentValue\":330.0,\"pnl\":30.0,\"purchaseDate\":\"2026-01-05\",\"groupName\":null,\"paidFromOutside\":false},"
                + "{\"id\":" + shares.at("/1/id") + ",\"name\":\"Apple\",\"symbol\":\"AAPL\",\"exchange\":null,"
                + "\"quantity\":3.0,\"price\":0.1,\"originalValue\":" + 0.1 * 3 + ",\"currentPrice\":110.0,"
                + "\"currentValue\":330.0,\"pnl\":" + (110 - 0.1) * 3 + ",\"purchaseDate\":\"2026-01-05\",\"groupName\":null,\"paidFromOutside\":false}]",
                send("GET", "/api/stock", ""));
        assertNotEquals(shares.at("/0/id"), shares.at("/1/id"));
    }

    @Test
    void addsAStockToAGroupAndKeepsItWhenTheGroupIsDeleted() throws Exception {
        send("POST", "/api/groups", "{\"name\":\"Tech\"}");
        long group = only("/api/groups").get("id").asLong();
        send("POST", "/api/stock", "{\"symbol\":\"AAPL\",\"price\":100,\"quantity\":2,\"groupId\":" + group + "}");
        assertEquals("Tech", only("/api/stock").get("groupName").asText());

        send("DELETE", "/api/groups/" + group, "");

        assertTrue(only("/api/stock").get("groupName").isNull());
    }

    @Test
    void aHoldingWithoutADateIsBoughtToday() throws Exception {
        LocalDate before = LocalDate.now();
        addOneOfEach("");

        for (String path : List.of("/api/crypto", "/api/stock")) {
            LocalDate day = LocalDate.parse(only(path).get("purchaseDate").asText());
            assertFalse(day.isBefore(before) || day.isAfter(LocalDate.now()), day.toString());
        }
    }

    private void addOneOfEach(String more) throws Exception {
        answers(200, "{\"message\":\"Crypto added to portfolio successfully\"}",
                send("POST", "/api/crypto", "{\"id\":\"bitcoin\",\"price\":0,\"quantity\":1" + more + "}"));
        answers(200, "{\"message\":\"Stock added to portfolio successfully\"}",
                send("POST", "/api/stock", "{\"symbol\":\"AAPL\",\"price\":0,\"quantity\":1" + more + "}"));
    }

    @Test
    void addsWithoutAGroupIfItIsMissing() throws Exception {
        addOneOfEach(",\"groupId\":999999");

        assertTrue(only("/api/crypto").get("groupName").isNull());
        assertTrue(only("/api/stock").get("groupName").isNull());
    }

    @Test
    void nobodySeesOrUsesWhatBelongsToSomeoneElse() throws Exception {
        send("POST", "/api/groups", "{\"name\":\"Theirs\"}");
        long theirs = only("/api/groups").get("id").asLong();
        addOneOfEach("");
        signUp(UUID.randomUUID() + "@example.com");

        for (String path : List.of("/api/groups", "/api/crypto", "/api/stock")) {
            answers(200, "[]", send("GET", path, ""));
        }
        for (HttpResponse<String> response : List.of(
                send("PUT", "/api/groups/" + theirs, "{\"name\":\"Mine\"}"), send("DELETE", "/api/groups/" + theirs, ""))) {
            assertEquals(404, response.statusCode());
            assertEquals("", response.body());
        }
        addOneOfEach(",\"groupId\":" + theirs);
        assertTrue(only("/api/crypto").get("groupName").isNull());
        assertTrue(only("/api/stock").get("groupName").isNull());
    }

    /** Even before it is checked whether the asset is known. */
    @Test
    void aMissingPortfolioIsNotFound() throws Exception {
        portfolios.delete(portfolios.findByUser(users.findByEmail(email).orElseThrow()).orElseThrow());

        for (HttpResponse<String> response : List.of(
                send("GET", "/api/crypto", ""), send("GET", "/api/stock", ""),
                send("GET", "/api/dashboard/portfolio-values", ""), send("GET", "/api/dashboard/portfolio-composition", ""),
                send("POST", "/api/crypto", "{\"id\":\"nothing\",\"price\":1,\"quantity\":1}"),
                send("POST", "/api/stock", "{\"symbol\":\"NOTHING\",\"price\":1,\"quantity\":1}"))) {
            answers(404, "{\"error\":\"Portfolio not found for user\"}", response);
        }
    }

    @Test
    void refusesAnAssetThatIsNotNamed() throws Exception {
        answers(400, "{\"error\":\"Invalid asset ID\"}", send("POST", "/api/crypto", "{\"price\":1,\"quantity\":1}"));
        answers(400, "{\"error\":\"Invalid stock symbol\"}", send("POST", "/api/stock", "{\"price\":1,\"quantity\":1}"));
    }

    @Test
    void refusesInvalidInput() throws Exception {
        for (String path : List.of("/api/crypto", "/api/stock")) {
            answers(400, "{\"error\":\"Price is required. Quantity is required\"}", send("POST", path, "{}"));
            answers(400, "{\"error\":\"Price cannot be negative. Purchase date cannot be in the future. Quantity must be more than 0\"}",
                    send("POST", path, "{\"price\":-1,\"quantity\":0,\"purchaseDate\":\"2999-01-01\"}"));
            answers(400, "{\"error\":\"Price is too large. Quantity is too large\"}",
                    send("POST", path, "{\"price\":1e20,\"quantity\":1e20}"));
            answers(400, "{\"error\":\"Failed to read request\"}", send("POST", path, "{\"price\":\"much\"}"));
        }
        answers(400, "{\"error\":\"Name is required\"}", send("POST", "/api/groups", "{\"name\":\" \"}"));
        answers(400, "{\"error\":\"Name is too long\"}", send("POST", "/api/groups", "{\"name\":\"" + "x".repeat(256) + "\"}"));
    }

    @Test
    void aFailedPriceLookupAddsNoHolding() throws Exception {
        when(cryptos.getCryptoPriceInUsd(any())).thenThrow(new IOException("down"));
        stockList.save(new StockListItem("NOPRICE", null, null, null, null));
        try {
            answers(502, "{\"error\":\"Error fetching current price for crypto bitcoin\"}",
                    send("POST", "/api/crypto", "{\"id\":\"bitcoin\",\"price\":1,\"quantity\":1}"));
            answers(502, "{\"error\":\"No price is available for stock NOPRICE\"}",
                    send("POST", "/api/stock", "{\"symbol\":\"NOPRICE\",\"price\":1,\"quantity\":1}"));
        } finally {
            stockList.delete(stockList.findBySymbol("NOPRICE").orElseThrow());
        }

        answers(200, "[]", send("GET", "/api/crypto", ""));
        answers(200, "[]", send("GET", "/api/stock", ""));
    }

    @Test
    void listsEveryFieldOfTheKnownAssets() throws Exception {
        CryptoListItem coin = cryptoList.save(new CryptoListItem("zcash", null, null));
        StockListItem stock = stockList.save(new StockListItem("ZZZ", null, null, "ETF", "Active"));
        try {
            answers(200, "[{\"id\":\"bitcoin\",\"name\":\"Bitcoin\",\"symbol\":\"btc\"},{\"id\":\"zcash\",\"name\":null,\"symbol\":null}]",
                    send("GET", "/api/crypto/list", ""));
            answers(200, "[{\"symbol\":\"AAPL\",\"name\":\"Apple\",\"exchange\":\"NASDAQ\",\"assetType\":\"Stock\",\"status\":null},"
                    + "{\"symbol\":\"ZZZ\",\"name\":null,\"exchange\":null,\"assetType\":\"ETF\",\"status\":\"Active\"}]",
                    send("GET", "/api/stock/list", ""));
        } finally {
            cryptoList.delete(coin);
            stockList.delete(stock);
        }
    }

    @Test
    void renamesAndDeletesAGroup() throws Exception {
        send("POST", "/api/groups", "{\"name\":\"Old\"}");
        long group = only("/api/groups").get("id").asLong();

        answers(200, "{\"message\":\"Group updated successfully\"}", send("PUT", "/api/groups/" + group, "{\"name\":\"New\"}"));
        answers(200, "[{\"id\":" + group + ",\"name\":\"New\"}]", send("GET", "/api/groups", ""));
        answers(200, "{\"message\":\"Group deleted successfully\"}", send("DELETE", "/api/groups/" + group, ""));
        answers(200, "[]", send("GET", "/api/groups", ""));
    }

    @Test
    void aMissingGroupIsNotFoundWithoutAReason() throws Exception {
        for (HttpResponse<String> response : List.of(
                send("PUT", "/api/groups/999999", "{\"name\":\"New\"}"), send("DELETE", "/api/groups/999999", ""))) {
            assertEquals(404, response.statusCode());
            assertEquals("", response.body());
        }
    }

    @Test
    void theDashboardAddsUpTheHoldings() throws Exception {
        send("POST", "/api/crypto", "{\"id\":\"bitcoin\",\"price\":100,\"quantity\":2,\"purchaseDate\":\"2026-01-05\"}");
        send("POST", "/api/stock", "{\"symbol\":\"AAPL\",\"price\":100,\"quantity\":2,\"purchaseDate\":\"2026-01-05\"}");

        answers(200, "{\"Crypto\":50.0,\"Stock\":50.0}", send("GET", "/api/dashboard/portfolio-composition", ""));
        answers(200, "{\"Original Value\":400.0,\"Current Value\":520.0}", send("GET", "/api/dashboard/portfolio-values", ""));
        answers(200, "{\"cryptoPnl\":100.0,\"stockPnl\":20.0}", send("GET", "/api/dashboard/pnl-summary", ""));
        answers(200, "{\"Bitcoin\":100.0,\"Apple\":20.0}", send("GET", "/api/dashboard/pnl-assets", ""));
        answers(200, "{}", send("GET", "/api/dashboard/group-pnl", ""));
    }

    @Test
    void showsTheSignedInUser() throws Exception {
        JsonNode me = json.readTree(send("GET", "/api/user/me", "").body());

        assertEquals(json.readTree("{\"id\":" + me.get("id") + ",\"email\":\"" + email + "\",\"username\":\"someone\","
                + "\"firstName\":\"Test\",\"lastName\":\"User\"}"), me);
    }
}
