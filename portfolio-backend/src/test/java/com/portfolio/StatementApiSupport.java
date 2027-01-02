package com.portfolio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.portfolio.repository.BankAccountRepository;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.StatementImportRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Uploads invented statements over real HTTP. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:statements",
        "jwt.secret.key=dGVzdC1vbmx5LXNpZ25pbmcta2V5LXRlc3Qtb25seS1zaWduaW5nLWtleS10ZXN0LW9ubHktc2lnbmluZy1rZXktdGVzdC1vbmx5LXNpZ25pbmcta2V5LQ==",
        "spring.security.oauth2.client.registration.google.client-id=test",
        "spring.security.oauth2.client.registration.google.client-secret=test"
})
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
abstract class StatementApiSupport {


    protected static final String HEADER =
            "Type,Product,Started Date,Completed Date,Description,Amount,Fee,Currency,State,Balance\n";
    protected static final String COFFEE =
            "Card Payment,Current,2026-12-01 08:00:00,2026-12-02 03:00:00,Bean Cafe,-900.00,0.00,HUF,COMPLETED,9100.00\n";
    protected static final String RENT =
            "Transfer,Current,2026-12-03 09:00:00,2026-12-03 09:00:05,To Invented Person,-5000.00,25.00,HUF,COMPLETED,4075.00\n";
    protected static final String PENDING =
            "Card Payment,Current,2026-12-04 09:00:00,,Slow Shop,-100.00,0.00,HUF,PENDING,\n";
    protected static final String SAVED_UP =
            "Transfer,Savings,2026-12-05 09:00:00,2026-12-05 09:00:00,To pocket HUF Holiday from HUF,2000.00,0.00,HUF,COMPLETED,2000.00\n";
    protected static final String TO_HOLIDAY =
            "Transfer,Current,2026-12-05 09:00:00,2026-12-05 09:00:00,To pocket HUF Holiday from HUF,-2000.00,0.00,HUF,COMPLETED,2075.00\n";
    protected static final String TAKEN_OUT =
            "Transfer,Savings,2026-12-06 09:00:00,2026-12-06 09:00:00,Pocket Withdrawal,-500.00,0.00,HUF,COMPLETED,1500.00\n";
    protected static final String BACK =
            "Transfer,Current,2026-12-06 09:00:00,2026-12-06 09:00:00,Pocket Withdrawal,500.00,0.00,HUF,COMPLETED,2575.00\n";
    protected static final String FROM_FRIEND =
            "Transfer,Savings,2026-12-07 09:00:00,2026-12-07 09:00:00,Transfer from Invented Person,300.00,0.00,HUF,COMPLETED,1800.00\n";
    protected static final String WITH_POCKETS =
            HEADER + COFFEE + RENT + TO_HOLIDAY + BACK + SAVED_UP + TAKEN_OUT + FROM_FRIEND;

    protected static final String NEW_CURRENT = """
            [{"currency":"HUF","newName":"Everyday","joint":false}]""";

    @LocalServerPort
    protected int port;
    @Autowired
    protected BankAccountRepository accounts;
    @Autowired
    protected BankTransactionRepository transactions;
    @Autowired
    protected StatementImportRepository imports;
    @Autowired
    protected JdbcTemplate jdbc;

    /** Before each test, because the level is one for the whole process: a context that starts in between sets it back. */
    @BeforeEach
    void logWhatSpringAnswers() {
        LoggingSystem.get(getClass().getClassLoader()).setLogLevel("org.springframework.web", LogLevel.DEBUG);
    }

    protected final HttpClient client = HttpClient.newHttpClient();
    protected final ObjectMapper json = new ObjectMapper();

    protected HttpResponse<String> send(HttpRequest.Builder request, String token) throws Exception {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    protected HttpRequest.Builder to(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    protected String signUp() throws Exception {
        return json.readTree(send(to("/api/auth/register").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"username":"someone","email":"%s@example.com","password":"Secret123!","firstName":"A","lastName":"B"}"""
                        .formatted(UUID.randomUUID()))), null).body()).path("token").asText();
    }

    protected HttpResponse<String> upload(String path, String file, String choices, String token) throws Exception {
        return upload(path, file.getBytes(StandardCharsets.UTF_8), choices, token);
    }

    protected HttpResponse<String> upload(String path, byte[] file, String choices, String token) throws Exception {
        return upload(path, file, choices, null, null, token);
    }

    protected HttpResponse<String> upload(String path, String file, String choices, String categories, String token) throws Exception {
        return upload(path, file.getBytes(StandardCharsets.UTF_8), choices, categories, null, token);
    }

    /** @param undone the pairs the user does not want */
    protected HttpResponse<String> upload(String path, byte[] file, String choices, String categories, String undone, String token)
            throws Exception {
        String start = """
                --limit\r
                Content-Disposition: form-data; name="file"; filename="statement"\r
                Content-Type: application/octet-stream\r
                \r
                """;
        String body = "\r\n";
        if (choices != null) {
            body += jsonPart("choices", choices);
        }
        if (categories != null) {
            body += jsonPart("categories", categories);
        }
        if (undone != null) {
            body += jsonPart("undonePairs", undone);
        }
        return send(to(path).header("Content-Type", "multipart/form-data; boundary=limit")
                .POST(HttpRequest.BodyPublishers.concat(HttpRequest.BodyPublishers.ofString(start),
                        HttpRequest.BodyPublishers.ofByteArray(file),
                        HttpRequest.BodyPublishers.ofString(body + "--limit--\r\n"))), token);
    }

    private static String jsonPart(String name, String content) {
        return "--limit\r\nContent-Disposition: form-data; name=\"" + name + "\"; filename=\"blob\"\r\n"
                + "Content-Type: application/json\r\n\r\n" + content + "\r\n";
    }

    protected JsonNode preview(String file, String choices, String token) throws Exception {
        HttpResponse<String> response = upload("/api/statements/preview", file, choices, token);
        assertEquals(200, response.statusCode(), response.body());
        return json.readTree(response.body()).path("sections");
    }

    protected int save(String file, String choices, String token) throws Exception {
        HttpResponse<String> response = upload("/api/statements", file, choices, token);
        assertEquals(200, response.statusCode(), response.body());
        return json.readTree(response.body()).path("saved").asInt();
    }

    /** For rows that are repeated in a test without working out their balances. */
    protected int saveConfirmed(String file, String choices, String token) throws Exception {
        HttpResponse<String> response = upload("/api/statements?confirmed=true", file, choices, token);
        assertEquals(200, response.statusCode(), response.body());
        return json.readTree(response.body()).path("saved").asInt();
    }

    protected String error(HttpResponse<String> response) throws Exception {
        assertEquals(400, response.statusCode());
        return json.readTree(response.body()).path("error").asText();
    }

    protected JsonNode get(String path, String token) throws Exception {
        return json.readTree(send(to(path).GET(), token).body());
    }

    /** @return the id of a new subcategory of a spending category */
    protected long subcategory(String name, long parent, String token) throws Exception {
        HttpResponse<String> response = send(to("/api/categories").header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(
                "{\"name\":\"%s\",\"type\":\"SPENDING\",\"fixed\":false,\"parentId\":%d}".formatted(name, parent))), token);
        assertEquals(201, response.statusCode(), response.body());
        return json.readTree(response.body()).path("id").asLong();
    }

    protected long onlyAccount(String token) throws Exception {
        JsonNode list = get("/api/bank-accounts", token);
        assertEquals(1, list.size());
        return list.get(0).path("id").asLong();
    }

    protected static String into(long account) {
        return "[{\"currency\":\"HUF\",\"accountId\":" + account + "}]";
    }

    /** Current or Savings of a statement in one currency. */
    protected static JsonNode part(JsonNode sections, int number) {
        assertEquals(1, sections.size());
        return sections.get(0).path("parts").get(number);
    }

    protected static List<String> statuses(JsonNode section) {
        return StreamSupport.stream(section.path("rows").spliterator(), false)
                .map(row -> row.path("status").asText()).toList();
    }

    protected HttpResponse<String> put(String path, String body, String token) throws Exception {
        return send(to(path).header("Content-Type", "application/json").PUT(HttpRequest.BodyPublishers.ofString(body)), token);
    }

}
