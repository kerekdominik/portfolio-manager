package com.portfolio;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.portfolio.dto.external.api.crypto.CurrentCryptoResponse;
import com.portfolio.entity.User;
import com.portfolio.entity.asset.external.CryptoListItem;
import com.portfolio.entity.enums.Role;
import com.portfolio.repository.CryptoListRepository;
import com.portfolio.repository.UserRepository;
import com.portfolio.service.ExternalCryptoService;
import com.portfolio.service.ExternalStockService;
import com.portfolio.service.impl.OAuth2CodeService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

/**
 * Real HTTP against a running server: Spring renders errors through an internal dispatch that MockMvc does not
 * perform, so only this shows the status the browser actually gets.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        // throwaway values so the test needs no environment
        "jwt.secret.key=dGVzdC1vbmx5LXNpZ25pbmcta2V5LXRlc3Qtb25seS1zaWduaW5nLWtleS10ZXN0LW9ubHktc2lnbmluZy1rZXktdGVzdC1vbmx5LXNpZ25pbmcta2V5LQ==",
        "spring.security.oauth2.client.registration.google.client-id=test",
        "spring.security.oauth2.client.registration.google.client-secret=test"
})
@ActiveProfiles("test")
class RunningServerTest {

    @Autowired
    private OAuth2CodeService codes;

    @LocalServerPort
    private int port;

    // keep the startup imports and price lookups off the network
    @MockitoBean
    private ExternalCryptoService cryptos;
    @MockitoBean
    private ExternalStockService stocks;

    @Autowired
    private UserRepository users;
    @Autowired
    private CryptoListRepository coins;

    private final HttpClient client = HttpClient.newHttpClient();

    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void aSignedInUserGetsTheRealErrorStatus() throws Exception {
        String registered = send("POST", "/api/auth/register", """
                {"username":"status","email":"status@example.com","password":"Secret123!",
                 "firstName":"A","lastName":"B"}""", null).body();
        String token = new ObjectMapper().readTree(registered).path("token").asText();

        assertEquals(404, send("DELETE", "/api/watchlist/999", "", token).statusCode());
        assertEquals(400, send("POST", "/api/watchlist",
                "{\"type\":\"CRYPTOCURRENCY\",\"externalId\":\"nope\"}", token).statusCode());
    }

    private String signUp(String email) throws Exception {
        String registered = send("POST", "/api/auth/register", """
                {"username":"someone","email":"%s","password":"Secret123!","firstName":"A","lastName":"B"}"""
                .formatted(email), null).body();
        return new ObjectMapper().readTree(registered).path("token").asText();
    }

    private void assertRefused(int status, String message, HttpResponse<String> response) throws Exception {
        assertEquals(status, response.statusCode(), response.body());
        assertEquals(message, new ObjectMapper().readTree(response.body()).path("error").asText());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"id":"bitcoin","price":1,"quantity":0}                              | Quantity must be more than 0
            {"id":"bitcoin","price":1,"quantity":-2}                             | Quantity must be more than 0
            {"id":"bitcoin","price":1}                                           | Quantity is required
            {"id":"bitcoin","price":-1,"quantity":1}                             | Price cannot be negative
            {"id":"bitcoin","quantity":1}                                        | Price is required
            {"id":"bitcoin","price":1,"quantity":1,"purchaseDate":"2999-01-01"}  | Purchase date cannot be in the future
            {"id":"bitcoin","price":"abc","quantity":1}                          | Failed to read request
            """)
    void aBadPurchaseIsRefusedWithAReason(String body, String reason) throws Exception {
        String token = signUp("bad" + (body + reason).hashCode() + "@example.com");

        assertRefused(400, reason, send("POST", "/api/crypto", body, token));
        if (!reason.startsWith("Failed")) {
            assertRefused(400, reason, send("PUT", "/api/stock/1", body, token));
        }
    }

    @Test
    void aGoodPurchaseIsSaved_alsoForFreeAndWithoutAGroup() throws Exception {
        coins.save(new CryptoListItem("bitcoin", "btc", "Bitcoin"));
        when(cryptos.getCryptoPriceInUsd("bitcoin"))
                .thenReturn(new CurrentCryptoResponse(Map.of("bitcoin", Map.of("usd", 5.0))));

        // the form sends an empty group when none is chosen
        assertEquals(200, send("POST", "/api/crypto", """
                {"id":"bitcoin","price":0,"quantity":0.5,"purchaseDate":"2025-07-18","groupId":""}""",
                signUp("good@example.com")).statusCode());
    }

    @Test
    void otherRefusalsAlsoGiveAReason() throws Exception {
        String token = signUp("other@example.com");

        assertRefused(400, "Name is required", send("POST", "/api/groups", "{\"name\":\"  \"}", token));
        assertRefused(400, "Invalid asset ID", send("POST", "/api/crypto", "{\"price\":1,\"quantity\":1}", token));
        assertRefused(400, "Invalid stock symbol", send("POST", "/api/stock", "{\"price\":1,\"quantity\":1}", token));
        assertRefused(404, "Not on the watchlist", send("DELETE", "/api/watchlist/999", "", token));
        assertRefused(409, "Email already in use", send("POST", "/api/auth/register", """
                {"username":"x","email":"other@example.com","password":"Secret123!","firstName":"A","lastName":"B"}""", null));
        assertRefused(400, "Password should have at least 6 characters", send("POST", "/api/auth/register", """
                {"username":"x","email":"short@example.com","password":"abc","firstName":"A","lastName":"B"}""", null));
    }

    @Test
    void aPriceProviderFailureIsNotOurError() throws Exception {
        coins.save(new CryptoListItem("ethereum", "eth", "Ethereum"));
        when(cryptos.getCryptoPriceInUsd("ethereum")).thenThrow(new IOException("down"));

        assertRefused(502, "Error fetching current price for crypto ethereum", send("POST", "/api/crypto",
                "{\"id\":\"ethereum\",\"price\":1,\"quantity\":1}", signUp("provider@example.com")));
    }

    @Test
    void aWrongPasswordIsStillA401() throws Exception {
        signUp("login@example.com");

        assertEquals(401, send("POST", "/api/auth/login",
                "{\"email\":\"login@example.com\",\"password\":\"wrong-one\"}", null).statusCode());
    }

    @Test
    void registeringCannotChooseARole() throws Exception {
        int status = send("POST", "/api/auth/register", """
                {"username":"sneaky","email":"sneaky@example.com","password":"Secret123!",
                 "firstName":"A","lastName":"B","role":"ADMIN"}""", null).statusCode();

        assertEquals(200, status);
        assertEquals(Role.USER, users.findByEmail("sneaky@example.com").orElseThrow().getRole());
    }

    @Test
    void anUnauthenticatedRequestIsStillRefused() throws Exception {
        assertEquals(401, send("GET", "/api/watchlist", "", null).statusCode());
    }

    @Test
    void aOneTimeSignInCodeIsSwappedForItsTokenOnce() throws Exception {
        String body = "{\"code\":\"" + codes.issue("the-token") + "\"}";

        HttpResponse<String> first = send("POST", "/api/auth/oauth2/token", body, null);
        assertEquals(200, first.statusCode());
        assertEquals("the-token", new ObjectMapper().readTree(first.body()).path("token").asText());

        assertEquals(401, send("POST", "/api/auth/oauth2/token", body, null).statusCode());
        assertEquals(400, send("POST", "/api/auth/oauth2/token", "{}", null).statusCode());
    }

    @Test
    void aGoogleOnlyAccountCannotBeOpenedWithAPassword() throws Exception {
        User user = new User();
        user.setEmail("google-only@example.com");
        user.setUsername("google-only");
        users.save(user);

        assertEquals(401, send("POST", "/api/auth/login",
                "{\"email\":\"google-only@example.com\",\"password\":\"anything\"}", null).statusCode());
    }
}
