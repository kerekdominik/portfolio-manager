package com.portfolio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.portfolio.dto.external.api.crypto.CurrentCryptoResponse;
import com.portfolio.dto.external.api.stock.StockQuote;
import com.portfolio.entity.asset.external.CryptoListItem;
import com.portfolio.entity.asset.external.StockListItem;
import com.portfolio.repository.CryptoListRepository;
import com.portfolio.repository.StockListRepository;
import com.portfolio.service.ExternalCryptoService;
import com.portfolio.service.ExternalStockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        token = json.readTree(send("POST", "/api/auth/register",
                "{\"username\":\"someone\",\"firstName\":\"Test\",\"lastName\":\"User\",\"email\":\"" + email + "\",\"password\":\"Secret123!\"}").body())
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
                + "\"pnl\":100.0,\"purchaseDate\":\"2026-01-05\",\"groupName\":\"Long term\"}"), saved);
        answers(200, "[]", send("GET", "/api/stock", ""));
    }

    @Test
    void addsAndListsAStock() throws Exception {
        answers(200, "{\"message\":\"Stock added to portfolio successfully\"}", send("POST", "/api/stock",
                "{\"symbol\":\"AAPL\",\"price\":100,\"quantity\":2,\"purchaseDate\":\"2026-01-05\"}"));

        JsonNode saved = only("/api/stock");
        assertEquals(json.readTree("{\"id\":" + saved.get("id") + ",\"name\":\"Apple\",\"symbol\":\"AAPL\",\"exchange\":null,"
                + "\"quantity\":2.0,\"price\":100.0,\"originalValue\":200.0,\"currentPrice\":110.0,\"currentValue\":220.0,"
                + "\"pnl\":20.0,\"purchaseDate\":\"2026-01-05\",\"groupName\":null}"), saved);
        answers(200, "[]", send("GET", "/api/crypto", ""));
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
