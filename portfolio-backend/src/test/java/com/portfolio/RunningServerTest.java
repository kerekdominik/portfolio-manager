package com.portfolio;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.portfolio.entity.enums.Role;
import com.portfolio.repository.UserRepository;
import com.portfolio.service.ExternalCryptoService;
import com.portfolio.service.ExternalStockService;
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

import static org.junit.jupiter.api.Assertions.assertEquals;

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

    @LocalServerPort
    private int port;

    // keep the startup imports and price lookups off the network
    @MockitoBean
    private ExternalCryptoService cryptos;
    @MockitoBean
    private ExternalStockService stocks;

    @Autowired
    private UserRepository users;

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
}
