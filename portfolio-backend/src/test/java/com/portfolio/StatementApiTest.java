package com.portfolio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.portfolio.entity.BankTransaction;
import com.portfolio.repository.BankAccountRepository;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.StatementImportRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Uploading a statement over real HTTP. All statements here are invented. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:statements",
        "logging.level.org.springframework.web=DEBUG",
        "jwt.secret.key=dGVzdC1vbmx5LXNpZ25pbmcta2V5LXRlc3Qtb25seS1zaWduaW5nLWtleS10ZXN0LW9ubHktc2lnbmluZy1rZXktdGVzdC1vbmx5LXNpZ25pbmcta2V5LQ==",
        "spring.security.oauth2.client.registration.google.client-id=test",
        "spring.security.oauth2.client.registration.google.client-secret=test"
})
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class StatementApiTest {

    private static final String HEADER =
            "Type,Product,Started Date,Completed Date,Description,Amount,Fee,Currency,State,Balance\n";
    private static final String COFFEE =
            "Card Payment,Current,2026-12-01 08:00:00,2026-12-02 03:00:00,Bean Cafe,-900.00,0.00,HUF,COMPLETED,9100.00\n";
    private static final String RENT =
            "Transfer,Current,2026-12-03 09:00:00,2026-12-03 09:00:05,To Invented Person,-5000.00,25.00,HUF,COMPLETED,4075.00\n";
    private static final String PENDING =
            "Card Payment,Current,2026-12-04 09:00:00,,Slow Shop,-100.00,0.00,HUF,PENDING,\n";
    private static final String SAVED_UP =
            "Transfer,Savings,2026-12-05 09:00:00,2026-12-05 09:00:00,To pocket,2000.00,0.00,HUF,COMPLETED,2000.00\n";

    private static final String NEW_CURRENT = """
            [{"product":"Current","currency":"HUF","newName":"Everyday","joint":false}]""";

    @LocalServerPort
    private int port;
    @Autowired
    private BankAccountRepository accounts;
    @Autowired
    private BankTransactionRepository transactions;
    @Autowired
    private StatementImportRepository imports;
    @Autowired
    private JdbcTemplate jdbc;

    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();

    private HttpResponse<String> send(HttpRequest.Builder request, String token) throws Exception {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder to(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private String signUp() throws Exception {
        return json.readTree(send(to("/api/auth/register").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"username":"someone","email":"%s@example.com","password":"Secret123!","firstName":"A","lastName":"B"}"""
                        .formatted(UUID.randomUUID()))), null).body()).path("token").asText();
    }

    private HttpResponse<String> upload(String path, String file, String choices, String token) throws Exception {
        String body = "--limit\r\nContent-Disposition: form-data; name=\"file\"; filename=\"statement.csv\"\r\n"
                + "Content-Type: text/csv\r\n\r\n" + file + "\r\n";
        if (choices != null) {
            body += "--limit\r\nContent-Disposition: form-data; name=\"choices\"; filename=\"blob\"\r\n"
                    + "Content-Type: application/json\r\n\r\n" + choices + "\r\n";
        }
        return send(to(path).header("Content-Type", "multipart/form-data; boundary=limit")
                .POST(HttpRequest.BodyPublishers.ofString(body + "--limit--\r\n")), token);
    }

    private JsonNode preview(String file, String choices, String token) throws Exception {
        HttpResponse<String> response = upload("/api/statements/preview", file, choices, token);
        assertEquals(200, response.statusCode(), response.body());
        return json.readTree(response.body()).path("sections");
    }

    private int save(String file, String choices, String token) throws Exception {
        HttpResponse<String> response = upload("/api/statements", file, choices, token);
        assertEquals(200, response.statusCode(), response.body());
        return json.readTree(response.body()).path("saved").asInt();
    }

    /** For rows that are repeated in a test without working out their balances. */
    private int saveConfirmed(String file, String choices, String token) throws Exception {
        HttpResponse<String> response = upload("/api/statements?confirmed=true", file, choices, token);
        assertEquals(200, response.statusCode(), response.body());
        return json.readTree(response.body()).path("saved").asInt();
    }

    private String error(HttpResponse<String> response) throws Exception {
        assertEquals(400, response.statusCode());
        return json.readTree(response.body()).path("error").asText();
    }

    private JsonNode get(String path, String token) throws Exception {
        return json.readTree(send(to(path).GET(), token).body());
    }

    private long onlyAccount(String token) throws Exception {
        JsonNode list = get("/api/bank-accounts", token);
        assertEquals(1, list.size());
        return list.get(0).path("id").asLong();
    }

    private static String into(long account) {
        return "[{\"product\":\"Current\",\"currency\":\"HUF\",\"accountId\":" + account + "}]";
    }

    private static List<String> statuses(JsonNode section) {
        return StreamSupport.stream(section.path("rows").spliterator(), false)
                .map(row -> row.path("status").asText()).toList();
    }

    @Test
    void thePreviewShowsEveryRowAndSavesNothing() throws Exception {
        String token = signUp();
        long before = accounts.count() + transactions.count() + imports.count();

        JsonNode sections = preview(HEADER + COFFEE + SAVED_UP + RENT + PENDING, null, token);

        assertEquals(2, sections.size());
        assertEquals("Current", sections.get(0).path("product").asText());
        assertEquals("HUF", sections.get(0).path("currency").asText());
        assertEquals(List.of("NEW", "NEW", "SKIPPED"), statuses(sections.get(0)));
        assertEquals("To Invented Person", sections.get(0).path("rows").get(1).path("text").asText());
        assertEquals("Savings", sections.get(1).path("product").asText());
        assertTrue(sections.get(0).path("accountId").isNull());
        assertEquals(before, accounts.count() + transactions.count() + imports.count());
    }

    @Test
    void savesCompletedRowsToANewAccount() throws Exception {
        String token = signUp();

        assertEquals(2, save(HEADER + COFFEE + RENT + PENDING, NEW_CURRENT, token));

        JsonNode account = get("/api/bank-accounts", token).get(0);
        assertEquals("Everyday", account.path("name").asText());
        assertEquals("REVOLUT", account.path("bank").asText());
        assertEquals("HUF", account.path("currency").asText());
        assertFalse(account.path("joint").asBoolean());
        JsonNode list = get("/api/transactions", token).path("transactions");
        assertEquals(2, list.size());
        assertEquals("TRANSFER", list.get(0).path("kind").asText());
        assertEquals(-5000.0, list.get(0).path("amount").asDouble());
        assertEquals(25.0, list.get(0).path("fee").asDouble());
        assertTrue(list.get(0).path("shop").isNull());
        assertEquals("2026-12-02", list.get(1).path("day").asText());
        assertEquals("Bean Cafe", list.get(1).path("shop").asText());
        assertEquals("Everyday", list.get(1).path("accountName").asText());
    }

    @Test
    void currentAndSavingsAreTwoAccounts() throws Exception {
        String token = signUp();
        String file = HEADER + COFFEE + SAVED_UP;

        assertEquals("Choose an account for each part of the statement", error(upload("/api/statements", file, NEW_CURRENT, token)));
        assertEquals(0, get("/api/bank-accounts", token).size());

        assertEquals(2, save(file, """
                [{"product":"Current","currency":"HUF","newName":"Ours","joint":true},
                 {"product":"Savings","currency":"HUF","newName":"Pocket"}]""", token));
        JsonNode list = get("/api/bank-accounts", token);
        assertEquals(2, list.size());
        assertTrue(list.get(0).path("joint").asBoolean());
        long first = list.get(0).path("id").asLong();
        assertEquals(1, get("/api/transactions?account=" + first, token).path("transactions").size());

        assertEquals("Choose a different account for each part of the statement", error(upload("/api/statements", file, """
                [{"product":"Current","currency":"HUF","accountId":%1$d},{"product":"Savings","currency":"HUF","accountId":%1$d}]"""
                .formatted(first), token)));
    }

    @Test
    void anOverlappingFileAddsOnlyWhatIsNew() throws Exception {
        String token = signUp();
        save(HEADER + COFFEE, NEW_CURRENT, token);
        long account = onlyAccount(token);

        JsonNode suggested = preview(HEADER + COFFEE + RENT, null, token).get(0);
        assertEquals(account, suggested.path("accountId").asLong());
        assertEquals(List.of("SAVED", "NEW"), statuses(suggested));

        assertEquals(1, save(HEADER + COFFEE + RENT, into(account), token));
        assertEquals(0, save(HEADER + COFFEE + RENT, into(account), token));
        assertEquals(2, get("/api/transactions", token).path("transactions").size());
    }

    @Test
    void savedRowsAreNotSavedAgainToAnotherAccount() throws Exception {
        String token = signUp();
        save(HEADER + COFFEE, NEW_CURRENT, token);
        String reason = "These transactions are already saved to another account: Everyday";

        assertEquals(reason, error(upload("/api/statements", HEADER + COFFEE + RENT, NEW_CURRENT, token)));
        assertEquals(reason, error(upload("/api/statements/preview", HEADER + COFFEE + RENT, NEW_CURRENT, token)));
        assertEquals(1, get("/api/bank-accounts", token).size());
        assertEquals(1, get("/api/transactions", token).path("transactions").size());
    }

    @Test
    void savingTwiceAtOnceAddsTheRowsOnce() throws Exception {
        String token = signUp();
        ExecutorService both = Executors.newFixedThreadPool(2);
        try {
            Callable<HttpResponse<String>> save = () -> upload("/api/statements", HEADER + COFFEE + RENT, NEW_CURRENT, token);
            List<Integer> answers = new ArrayList<>();
            for (Future<HttpResponse<String>> answer : both.invokeAll(List.of(save, save))) {
                answers.add(answer.get().statusCode());
            }
            assertEquals(List.of(200, 400), answers.stream().sorted().toList());
        } finally {
            both.shutdown();
        }
        assertEquals(2, get("/api/transactions", token).path("transactions").size());
    }

    @Test
    void identicalPaymentsCompletedAtDifferentTimesInTwoFilesAreBothKept() throws Exception {
        String token = signUp();
        save(HEADER + COFFEE, NEW_CURRENT, token);

        assertEquals(1, save(HEADER + COFFEE.replace("2026-12-02 03", "2026-12-03 03"), into(onlyAccount(token)), token));
    }

    @Test
    void twoIdenticalPaymentsInOneFileAreBothKept() throws Exception {
        String token = signUp();
        // the pending twin must not change the numbering once it is gone from the next file
        String pendingTwin = COFFEE.replace("COMPLETED", "PENDING");

        assertEquals(2, saveConfirmed(HEADER + pendingTwin + COFFEE + COFFEE, NEW_CURRENT, token));
        assertEquals(0, saveConfirmed(HEADER + COFFEE + COFFEE, into(onlyAccount(token)), token));
    }

    @Test
    void namesAndMessagesAreNotSavedAndNothingIsLogged(CapturedOutput output) throws Exception {
        String token = signUp();
        String file = HEADER + COFFEE + RENT + RENT.replace("09:00:00", "10:00:00");
        preview(file, null, token);
        saveConfirmed(file, NEW_CURRENT, token);
        get("/api/transactions", token);
        upload("/api/statements/preview", file + "Transfer,To Invented Person\n", null, token);

        for (Map<String, Object> row : jdbc.queryForList("select * from bank_transaction")) {
            assertFalse(row.toString().contains("Invented Person"), row.toString());
        }
        List<String> partners = transactions.findAll().stream().map(BankTransaction::getPartnerHash).toList();
        assertTrue(partners.stream().anyMatch(hash -> hash != null && hash.matches("[0-9a-f]{64}")));
        assertFalse(output.getAll().contains("Invented Person"));
        assertFalse(output.getAll().contains("Bean Cafe"));
    }

    @Test
    void theSamePartnerHasADifferentHashForAnotherUser() throws Exception {
        String anna = signUp();
        String bela = signUp();
        String file = HEADER + RENT.replace("To Invented Person", "To Shared Friend") + RENT.replace("To Invented Person", "Payment from shared  friend");
        saveConfirmed(file, NEW_CURRENT, anna);
        long last = transactions.findAll().stream().mapToLong(BankTransaction::getId).max().orElseThrow();
        saveConfirmed(file, NEW_CURRENT, bela);

        List<String> hashes = transactions.findAll().stream().filter(row -> row.getId() > last - 2)
                .map(BankTransaction::getPartnerHash).toList();
        assertEquals(4, hashes.size());
        assertEquals(hashes.get(0), hashes.get(1));
        assertNotEquals(hashes.get(0), hashes.get(2));
    }

    @Test
    void anotherUsersAccountIsOutOfReach() throws Exception {
        String anna = signUp();
        save(HEADER + COFFEE, NEW_CURRENT, anna);
        long account = onlyAccount(anna);
        String bela = signUp();

        assertEquals(404, upload("/api/statements", HEADER + RENT, into(account), bela).statusCode());
        assertEquals(404, upload("/api/statements/preview", HEADER + RENT, into(account), bela).statusCode());
        assertEquals(404, send(to("/api/transactions?account=" + account).GET(), bela).statusCode());
        assertEquals(0, get("/api/bank-accounts", bela).size());
        assertEquals(0, get("/api/transactions", bela).path("transactions").size());
        assertEquals(401, send(to("/api/transactions").GET(), null).statusCode());
        assertEquals(401, upload("/api/statements", HEADER + RENT, NEW_CURRENT, null).statusCode());
    }

    @Test
    void refusesWhatItCannotUse() throws Exception {
        String token = signUp();
        save(HEADER + COFFEE, NEW_CURRENT, token);
        long account = onlyAccount(token);

        assertEquals("This is not a Revolut statement. Upload the CSV file exported from Revolut",
                error(upload("/api/statements", "a,b\n1,2\n", NEW_CURRENT, token)));
        for (String unclear : List.of("[null]", "[" + NEW_CURRENT.strip().substring(1, NEW_CURRENT.length() - 1) + "," + NEW_CURRENT.strip().substring(1))) {
            assertEquals("Choose an account for each part of the statement",
                    error(upload("/api/statements", HEADER + RENT, unclear, token)));
        }
        assertEquals("The account has another currency", error(upload("/api/statements",
                HEADER + COFFEE.replace("HUF", "EUR"), into(account).replace("HUF", "EUR"), token)));
        assertEquals("Name is required", error(upload("/api/statements", HEADER + RENT,
                NEW_CURRENT.replace("Everyday", " "), token)));
        assertEquals("Name is too long", error(upload("/api/statements", HEADER + RENT,
                NEW_CURRENT.replace("Everyday", "x".repeat(101)), token)));
        assertEquals(1, get("/api/transactions", token).path("transactions").size());
    }

    @Test
    void aFileOverTheLimitIsExplained() throws Exception {
        HttpResponse<String> response = upload("/api/statements/preview", HEADER + "x".repeat(1_100_000), null, signUp());

        assertEquals(413, response.statusCode());
        assertEquals("The file is larger than 1 MB", json.readTree(response.body()).path("error").asText());
    }

    @Test
    void theListComesInPages() throws Exception {
        String token = signUp();
        StringBuilder file = new StringBuilder(HEADER);
        for (int i = 0; i < 101; i++) {
            file.append(COFFEE.replace("08:00:00", "08:%02d:%02d".formatted(i / 60, i % 60)));
        }
        saveConfirmed(file.toString(), NEW_CURRENT, token);

        JsonNode first = get("/api/transactions", token);
        assertEquals(100, first.path("transactions").size());
        assertTrue(first.path("more").asBoolean());
        JsonNode second = get("/api/transactions?page=1", token);
        assertEquals(1, second.path("transactions").size());
        assertFalse(second.path("more").asBoolean());
    }

    private HttpResponse<String> delete(String path, String token) throws Exception {
        return send(to(path).DELETE(), token);
    }

    @Test
    void aBrokenBalanceHasToBeConfirmed() throws Exception {
        String token = signUp();
        String broken = HEADER + COFFEE + SAVED_UP + PENDING + RENT.replace("4075.00", "4000.00");

        JsonNode sections = preview(broken, null, token);
        assertEquals(2, sections.get(0).path("brokenRow").asInt());
        assertTrue(sections.get(1).path("brokenRow").isNull());

        String both = """
                [{"product":"Current","currency":"HUF","newName":"Everyday"},
                 {"product":"Savings","currency":"HUF","newName":"Pocket"}]""";
        assertEquals("The balances in the statement do not add up. Confirm that you want to save it",
                error(upload("/api/statements", broken, both, token)));
        assertEquals(0, get("/api/bank-accounts", token).size());
        HttpResponse<String> confirmed = upload("/api/statements?confirmed=true", broken, both, token);
        assertEquals(200, confirmed.statusCode());
        assertEquals(3, json.readTree(confirmed.body()).path("saved").asInt());
    }

    @Test
    void warnsWhenTheBalancesDoNotContinueTheChosenAccount() throws Exception {
        String token = signUp();
        save(HEADER + COFFEE, NEW_CURRENT, token);
        String into = into(onlyAccount(token));
        String unrelated = RENT.replace("4075.00", "70000.00");

        assertTrue(preview(HEADER + RENT, into, token).get(0).path("continues").asBoolean());
        assertFalse(preview(HEADER + unrelated, into, token).get(0).path("continues").asBoolean());
        // older than what is saved
        String before = COFFEE.replace("2026-12-0", "2026-11-0");
        assertTrue(preview(HEADER + before.replace("9100.00", "10000.00"), into, token).get(0).path("continues").asBoolean());
        assertFalse(preview(HEADER + before, into, token).get(0).path("continues").asBoolean());
        // a row that is saved already proves the account
        assertTrue(preview(HEADER + COFFEE + unrelated, into, token).get(0).path("continues").asBoolean());
        // no account to compare with
        assertTrue(preview(HEADER + unrelated, null, token).get(0).path("continues").asBoolean());
        // only a warning
        assertEquals(1, save(HEADER + unrelated, into, token));
    }

    @Test
    void continuesAnAccountWhoseRowsWereNotCompletedInTheOrderOfTheBalances() throws Exception {
        String token = signUp();
        String completedFirst = RENT.replace("2026-12-03 09:00:05", "2026-12-01 09:00:05");
        save(HEADER + COFFEE + completedFirst, NEW_CURRENT, token);

        String next = COFFEE.replace("2026-12-0", "2026-12-1").replace("9100.00", "3175.00");
        assertTrue(preview(HEADER + next, into(onlyAccount(token)), token).get(0).path("continues").asBoolean());
    }

    @Test
    void undoingAnImportRemovesExactlyItsRows() throws Exception {
        String token = signUp();
        save(HEADER + COFFEE, NEW_CURRENT, token);
        long account = onlyAccount(token);
        save(HEADER + COFFEE + RENT, into(account), token);

        JsonNode imports = get("/api/statements", token);
        assertEquals(2, imports.size());
        JsonNode newest = imports.get(0);
        assertEquals(account, newest.path("accountId").asLong());
        assertEquals("2026-12-02", newest.path("firstDay").asText());
        assertEquals("2026-12-03", newest.path("lastDay").asText());
        assertEquals(1, newest.path("rowCount").asInt());
        assertFalse(newest.path("importedAt").asText().isEmpty());

        String undo = "/api/statements/" + newest.path("id").asLong();
        assertEquals(404, delete(undo, signUp()).statusCode());
        assertEquals(204, delete(undo, token).statusCode());
        assertEquals(404, delete(undo, token).statusCode());

        JsonNode left = get("/api/transactions", token).path("transactions");
        assertEquals(1, left.size());
        assertEquals("Bean Cafe", left.get(0).path("shop").asText());
        assertEquals(1, get("/api/statements", token).size());
        // it can be uploaded again
        assertEquals(1, save(HEADER + COFFEE + RENT, into(account), token));
    }

    @Test
    void deletingAnAccountDeletesItsTransactionsOnly() throws Exception {
        String token = signUp();
        save(HEADER + COFFEE + SAVED_UP, """
                [{"product":"Current","currency":"HUF","newName":"Everyday"},
                 {"product":"Savings","currency":"HUF","newName":"Pocket"}]""", token);
        String everyday = "/api/bank-accounts/" + get("/api/bank-accounts", token).get(0).path("id").asLong();

        assertEquals(404, delete(everyday, signUp()).statusCode());
        assertEquals(204, delete(everyday, token).statusCode());

        assertEquals("Pocket", get("/api/bank-accounts", token).get(0).path("name").asText());
        assertEquals(1, get("/api/transactions", token).path("transactions").size());
        assertEquals(1, get("/api/statements", token).size());
        assertEquals(401, delete(everyday, null).statusCode());
    }
}
