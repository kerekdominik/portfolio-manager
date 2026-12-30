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
import java.nio.charset.StandardCharsets;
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
            "Transfer,Savings,2026-12-05 09:00:00,2026-12-05 09:00:00,To pocket HUF Holiday from HUF,2000.00,0.00,HUF,COMPLETED,2000.00\n";
    private static final String TO_HOLIDAY =
            "Transfer,Current,2026-12-05 09:00:00,2026-12-05 09:00:00,To pocket HUF Holiday from HUF,-2000.00,0.00,HUF,COMPLETED,2075.00\n";
    private static final String TAKEN_OUT =
            "Transfer,Savings,2026-12-06 09:00:00,2026-12-06 09:00:00,Pocket Withdrawal,-500.00,0.00,HUF,COMPLETED,1500.00\n";
    private static final String BACK =
            "Transfer,Current,2026-12-06 09:00:00,2026-12-06 09:00:00,Pocket Withdrawal,500.00,0.00,HUF,COMPLETED,2575.00\n";
    private static final String FROM_FRIEND =
            "Transfer,Savings,2026-12-07 09:00:00,2026-12-07 09:00:00,Transfer from Invented Person,300.00,0.00,HUF,COMPLETED,1800.00\n";
    private static final String WITH_POCKETS =
            HEADER + COFFEE + RENT + TO_HOLIDAY + BACK + SAVED_UP + TAKEN_OUT + FROM_FRIEND;

    private static final String NEW_CURRENT = """
            [{"currency":"HUF","newName":"Everyday","joint":false}]""";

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
        return upload(path, file.getBytes(StandardCharsets.UTF_8), choices, token);
    }

    private HttpResponse<String> upload(String path, byte[] file, String choices, String token) throws Exception {
        String start = """
                --limit\r
                Content-Disposition: form-data; name="file"; filename="statement"\r
                Content-Type: application/octet-stream\r
                \r
                """;
        String body = "\r\n";
        if (choices != null) {
            body += "--limit\r\nContent-Disposition: form-data; name=\"choices\"; filename=\"blob\"\r\n"
                    + "Content-Type: application/json\r\n\r\n" + choices + "\r\n";
        }
        return send(to(path).header("Content-Type", "multipart/form-data; boundary=limit")
                .POST(HttpRequest.BodyPublishers.concat(HttpRequest.BodyPublishers.ofString(start),
                        HttpRequest.BodyPublishers.ofByteArray(file),
                        HttpRequest.BodyPublishers.ofString(body + "--limit--\r\n"))), token);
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
        return "[{\"currency\":\"HUF\",\"accountId\":" + account + "}]";
    }

    /** Current or Savings of a statement in one currency. */
    private static JsonNode part(JsonNode sections, int number) {
        assertEquals(1, sections.size());
        return sections.get(0).path("parts").get(number);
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

        assertEquals("HUF", sections.get(0).path("currency").asText());
        assertEquals("Current", part(sections, 0).path("product").asText());
        assertEquals(List.of("NEW", "NEW", "SKIPPED"), statuses(part(sections, 0)));
        assertEquals("To Invented Person", part(sections, 0).path("rows").get(1).path("text").asText());
        assertEquals("Savings", part(sections, 1).path("product").asText());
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
    void currentAndPocketsAreOneAccount() throws Exception {
        String token = signUp();

        assertEquals(7, save(WITH_POCKETS, NEW_CURRENT, token));

        JsonNode account = get("/api/bank-accounts", token).get(0);
        assertEquals(account.path("id").asLong(), onlyAccount(token));
        assertEquals(2575.0, account.path("available").asDouble());
        assertEquals(1800.0, account.path("inPockets").asDouble());
        assertEquals(1, account.path("pockets").size());
        JsonNode pocket = account.path("pockets").get(0);
        assertEquals("Holiday", pocket.path("name").asText());
        assertFalse(pocket.path("shared").asBoolean());
        assertEquals(1, get("/api/statements", token).size());
        assertEquals(0, save(WITH_POCKETS, into(onlyAccount(token)), token));
    }

    @Test
    void anAccountWithoutPocketsHasNoPocketBalance() throws Exception {
        String token = signUp();
        save(HEADER + COFFEE, NEW_CURRENT, token);

        JsonNode account = get("/api/bank-accounts", token).get(0);
        assertEquals(9100.0, account.path("available").asDouble());
        assertTrue(account.path("inPockets").isNull());
        assertEquals(0, account.path("pockets").size());
    }

    @Test
    void aMoveToOrFromAPocketIsListedOnce() throws Exception {
        String token = signUp();
        save(WITH_POCKETS, NEW_CURRENT, token);

        JsonNode list = get("/api/transactions", token).path("transactions");
        assertEquals(5, list.size());
        JsonNode added = list.get(0);
        assertTrue(added.path("inPockets").asBoolean());
        assertTrue(added.path("move").isNull());
        assertTrue(added.path("madeByOther").asBoolean());
        assertTrue(added.path("pocket").isNull());
        assertEquals("FROM_POCKET", list.get(1).path("move").asText());
        assertEquals(500.0, list.get(1).path("amount").asDouble());
        assertTrue(list.get(1).path("pocket").isNull());
        assertEquals("TO_POCKET", list.get(2).path("move").asText());
        assertEquals(-2000.0, list.get(2).path("amount").asDouble());
        assertEquals("Holiday", list.get(2).path("pocket").asText());
        assertFalse(list.get(2).path("madeByOther").asBoolean());
        assertTrue(list.get(3).path("move").isNull());
        assertFalse(list.get(3).path("inPockets").asBoolean());
    }

    @Test
    void moneyFromAJointAccountIsNotMarkedAsSomeoneElses() throws Exception {
        String token = signUp();
        save(HEADER + SAVED_UP + FROM_FRIEND.replace("Invented Person", "Invented Person & Other Person")
                .replace("1800.00", "2300.00"), NEW_CURRENT, token);

        assertFalse(get("/api/transactions", token).path("transactions").get(0).path("madeByOther").asBoolean());
    }

    @Test
    void anUnnamedPocketRowCanBeNamed() throws Exception {
        String token = signUp();
        save(WITH_POCKETS, NEW_CURRENT, token);
        long withdrawal = get("/api/transactions", token).path("transactions").get(1).path("id").asLong();
        String path = "/api/transactions/" + withdrawal + "/pocket";

        assertEquals(204, put(path, """
                {"name":" Car  service ","madeByOther":true}""", token).statusCode());
        JsonNode named = get("/api/transactions", token).path("transactions").get(1);
        assertEquals("Car service", named.path("pocket").asText());
        // a move has a row on the user's own account, so they made it
        assertFalse(named.path("madeByOther").asBoolean());
        // both rows of the move get the name
        assertEquals(2, jdbc.queryForObject("select count(*) from bank_transaction t join pocket p on p.id = t.pocket_id "
                + "where p.name = 'Car service' and t.account_id = " + onlyAccount(token), Integer.class));
        assertEquals(2, get("/api/bank-accounts", token).get(0).path("pockets").size());

        // uploading again keeps it, and a pocket nothing belongs to any more is gone
        assertEquals(0, save(WITH_POCKETS, into(onlyAccount(token)), token));
        assertEquals("Car service", get("/api/transactions", token).path("transactions").get(1).path("pocket").asText());
        assertEquals(204, put(path, "{\"name\":null}", token).statusCode());
        assertEquals(1, get("/api/bank-accounts", token).get(0).path("pockets").size());

        assertEquals("Name is too long", error(put(path, "{\"name\":\"" + "x".repeat(101) + "\"}", token)));
        assertEquals(404, put(path, "{\"name\":\"Mine\"}", signUp()).statusCode());
        long rent = get("/api/transactions", token).path("transactions").get(3).path("id").asLong();
        assertEquals("This transaction is not from a pocket",
                error(put("/api/transactions/" + rent + "/pocket", "{\"name\":\"Holiday\"}", token)));
    }

    @Test
    void whoMadeAPocketRowCanBeCorrected() throws Exception {
        String token = signUp();
        save(WITH_POCKETS, NEW_CURRENT, token);
        long added = get("/api/transactions", token).path("transactions").get(0).path("id").asLong();

        assertEquals(204, put("/api/transactions/" + added + "/pocket", """
                {"name":"Holiday","madeByOther":false}""", token).statusCode());

        JsonNode corrected = get("/api/transactions", token).path("transactions").get(0);
        assertFalse(corrected.path("madeByOther").asBoolean());
        assertEquals("Holiday", corrected.path("pocket").asText());
    }

    @Test
    void aCorrectionSurvivesTheNextUpload() throws Exception {
        String token = signUp();
        save(WITH_POCKETS, NEW_CURRENT, token);
        long pocket = get("/api/bank-accounts", token).get(0).path("pockets").get(0).path("id").asLong();
        put("/api/pockets/" + pocket, "{\"shared\":true}", token);
        JsonNode added = get("/api/transactions", token).path("transactions").get(0);
        assertFalse(added.path("confirmed").asBoolean());

        put("/api/transactions/" + added.path("id").asLong() + "/pocket", "{\"name\":null,\"madeByOther\":true}", token);
        save(WITH_POCKETS, into(onlyAccount(token)), token);

        JsonNode corrected = get("/api/transactions", token).path("transactions").get(0);
        assertTrue(corrected.path("pocket").isNull());
        assertTrue(corrected.path("madeByOther").asBoolean());
        assertTrue(corrected.path("confirmed").asBoolean());
    }

    @Test
    void unsharingAPocketTakesBackWhatOthersAdded() throws Exception {
        String token = signUp();
        save(WITH_POCKETS, NEW_CURRENT, token);
        long withdrawal = get("/api/transactions", token).path("transactions").get(1).path("id").asLong();
        put("/api/transactions/" + withdrawal + "/pocket", "{\"name\":\"Car\"}", token);
        JsonNode pockets = get("/api/bank-accounts", token).get(0).path("pockets");
        String car = "/api/pockets/" + pockets.get(0).path("id").asLong();
        String holiday = "/api/pockets/" + pockets.get(1).path("id").asLong();

        put(car, "{\"shared\":true}", token);
        assertEquals("Car", get("/api/transactions", token).path("transactions").get(0).path("pocket").asText());
        put(car, "{\"shared\":false}", token);
        assertTrue(get("/api/transactions", token).path("transactions").get(0).path("pocket").isNull());
        put(holiday, "{\"shared\":true}", token);
        assertEquals("Holiday", get("/api/transactions", token).path("transactions").get(0).path("pocket").asText());
    }

    @Test
    void identicalMovesAreNamedOneByOne() throws Exception {
        String token = signUp();
        String car = "Holiday from";
        String file = HEADER + COFFEE + RENT + TO_HOLIDAY + TO_HOLIDAY.replace(car, "Car from").replace("2075.00", "75.00")
                + SAVED_UP + SAVED_UP.replace(car, "Car from").replace(",2000.00\n", ",4000.00\n");
        save(file, NEW_CURRENT, token);
        long account = onlyAccount(token);
        for (JsonNode row : get("/api/transactions", token).path("transactions")) {
            if ("Holiday".equals(row.path("pocket").asText())) {
                put("/api/transactions/" + row.path("id").asLong() + "/pocket", "{\"name\":\"Trip\"}", token);
            }
        }

        assertEquals(List.of("Car", "Trip"), jdbc.queryForList("select p.name from bank_transaction t join pocket p on p.id = t.pocket_id "
                + "where t.in_pockets = true and t.account_id = " + account + " order by p.name", String.class));
    }

    @Test
    void theOnlySharedPocketGetsWhatOthersAdd() throws Exception {
        String token = signUp();
        save(WITH_POCKETS, NEW_CURRENT, token);
        long pocket = get("/api/bank-accounts", token).get(0).path("pockets").get(0).path("id").asLong();

        assertEquals(404, put("/api/pockets/" + pocket, "{\"shared\":true}", signUp()).statusCode());
        assertEquals(204, put("/api/pockets/" + pocket, "{\"shared\":true}", token).statusCode());

        assertTrue(get("/api/bank-accounts", token).get(0).path("pockets").get(0).path("shared").asBoolean());
        assertEquals("Holiday", get("/api/transactions", token).path("transactions").get(0).path("pocket").asText());
        // later uploads as well
        save(WITH_POCKETS + FROM_FRIEND.replace("12-07", "12-08").replace("1800.00", "2100.00"), into(onlyAccount(token)), token);
        assertEquals("Holiday", get("/api/transactions", token).path("transactions").get(0).path("pocket").asText());
    }

    @Test
    void anOverlappingFileAddsOnlyWhatIsNew() throws Exception {
        String token = signUp();
        save(HEADER + COFFEE, NEW_CURRENT, token);
        long account = onlyAccount(token);

        JsonNode suggested = preview(HEADER + COFFEE + RENT, null, token);
        assertEquals(account, suggested.get(0).path("accountId").asLong());
        assertEquals(List.of("SAVED", "NEW"), statuses(part(suggested, 0)));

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

        String other = signUp();
        save(WITH_POCKETS, NEW_CURRENT, other);
        get("/api/bank-accounts", other);
        put("/api/transactions/" + get("/api/transactions", other).path("transactions").get(1).path("id").asLong() + "/pocket",
                "{\"name\":\"Secret plan\"}", other);
        assertFalse(output.getAll().contains("Holiday"));
        assertFalse(output.getAll().contains("Secret plan"));
        for (Map<String, Object> row : jdbc.queryForList("select * from pocket")) {
            assertFalse(row.toString().contains("Invented Person"), row.toString());
        }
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

        assertEquals("This is not a statement from Revolut (CSV) or OTP (Excel)",
                error(upload("/api/statements", "a,b\n1,2\n", NEW_CURRENT, token)));
        for (String unclear : List.of("[null]", "[" + NEW_CURRENT.strip().substring(1, NEW_CURRENT.length() - 1) + "," + NEW_CURRENT.strip().substring(1))) {
            assertEquals("Choose an account for the statement",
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

    private HttpResponse<String> put(String path, String body, String token) throws Exception {
        return send(to(path).header("Content-Type", "application/json").PUT(HttpRequest.BodyPublishers.ofString(body)), token);
    }

    private HttpResponse<String> delete(String path, String token) throws Exception {
        return send(to(path).DELETE(), token);
    }

    @Test
    void aBrokenBalanceHasToBeConfirmed() throws Exception {
        String token = signUp();
        String broken = HEADER + COFFEE + SAVED_UP + PENDING + RENT.replace("4075.00", "4000.00");

        JsonNode sections = preview(broken, null, token);
        assertEquals(2, part(sections, 0).path("brokenRow").asInt());
        assertTrue(part(sections, 1).path("brokenRow").isNull());

        assertEquals("The balances in the statement do not add up. Confirm that you want to save it",
                error(upload("/api/statements", broken, NEW_CURRENT, token)));
        assertEquals(0, get("/api/bank-accounts", token).size());
        HttpResponse<String> confirmed = upload("/api/statements?confirmed=true", broken, NEW_CURRENT, token);
        assertEquals(200, confirmed.statusCode());
        assertEquals(3, json.readTree(confirmed.body()).path("saved").asInt());
    }

    @Test
    void warnsWhenTheBalancesDoNotContinueTheChosenAccount() throws Exception {
        String token = signUp();
        save(HEADER + COFFEE, NEW_CURRENT, token);
        String into = into(onlyAccount(token));
        String unrelated = RENT.replace("4075.00", "70000.00");

        assertTrue(part(preview(HEADER + RENT, into, token), 0).path("continues").asBoolean());
        assertFalse(part(preview(HEADER + unrelated, into, token), 0).path("continues").asBoolean());
        // older than what is saved
        String before = COFFEE.replace("2026-12-0", "2026-11-0");
        assertTrue(part(preview(HEADER + before.replace("9100.00", "10000.00"), into, token), 0).path("continues").asBoolean());
        assertFalse(part(preview(HEADER + before, into, token), 0).path("continues").asBoolean());
        // a row that is saved already proves the account
        assertTrue(part(preview(HEADER + COFFEE + unrelated, into, token), 0).path("continues").asBoolean());
        // no account to compare with
        assertTrue(part(preview(HEADER + unrelated, null, token), 0).path("continues").asBoolean());
        // only a warning
        assertEquals(1, save(HEADER + unrelated, into, token));
    }

    @Test
    void continuesAnAccountWhoseRowsWereNotCompletedInTheOrderOfTheBalances() throws Exception {
        String token = signUp();
        String completedFirst = RENT.replace("2026-12-03 09:00:05", "2026-12-01 09:00:05");
        save(HEADER + COFFEE + completedFirst, NEW_CURRENT, token);

        String next = COFFEE.replace("2026-12-0", "2026-12-1").replace("9100.00", "3175.00");
        assertTrue(part(preview(HEADER + next, into(onlyAccount(token)), token), 0).path("continues").asBoolean());
    }

    @Test
    void undoingAnImportRemovesExactlyItsRows() throws Exception {
        String token = signUp();
        save(HEADER + COFFEE, NEW_CURRENT, token);
        long account = onlyAccount(token);
        save(HEADER + COFFEE + RENT, into(account), token);

        JsonNode listed = get("/api/statements", token);
        assertEquals(2, listed.size());
        JsonNode newest = listed.get(0);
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
    void undoingAnImportRemovesItsPockets() throws Exception {
        String token = signUp();
        save(WITH_POCKETS, NEW_CURRENT, token);

        assertEquals(204, delete("/api/statements/" + get("/api/statements", token).get(0).path("id").asLong(), token).statusCode());

        JsonNode account = get("/api/bank-accounts", token).get(0);
        assertEquals(0, account.path("pockets").size());
        assertTrue(account.path("available").isNull());
    }

    @Test
    void deletingAnAccountDeletesItsTransactionsOnly() throws Exception {
        String token = signUp();
        save(WITH_POCKETS, NEW_CURRENT, token);
        save(HEADER + COFFEE.replace("HUF", "EUR"), """
                [{"currency":"EUR","newName":"Euros"}]""", token);
        String everyday = "/api/bank-accounts/" + get("/api/bank-accounts", token).get(0).path("id").asLong();

        assertEquals(404, delete(everyday, signUp()).statusCode());
        assertEquals(204, delete(everyday, token).statusCode());

        assertEquals("Euros", get("/api/bank-accounts", token).get(0).path("name").asText());
        assertEquals(1, get("/api/transactions", token).path("transactions").size());
        assertEquals(1, get("/api/statements", token).size());
        assertEquals(401, delete(everyday, null).statusCode());
    }

    private static OtpFile december() {
        return new OtpFile()
                .row("3", "2026-12-05", "AZONNALI FIZETÉS", "Invented Person", "3000.0")
                .row("2", "2026-12-04", "HAVI CSOMAGDÍJ", "Invented Person", "-100.0")
                .row("1", "2026-12-02", OtpFile.CARD, "Bean Cafe", "-900.0");
    }

    /** The last row of the statement above and one later. */
    private static OtpFile later() {
        return new OtpFile().lastDay("2026-12-20")
                .row("4", "2026-12-15", OtpFile.CARD, "Tea House", "-500.0")
                .row("3", "2026-12-05", "AZONNALI FIZETÉS", "Invented Person", "3000.0");
    }

    private static String newOtp(String balance) {
        return "[{\"currency\":\"HUF\",\"newName\":\"Salary\",\"balance\":" + balance + "}]";
    }

    private static String intoOtp(long account, String balance) {
        return "[{\"currency\":\"HUF\",\"accountId\":" + account + ",\"balance\":" + balance + "}]";
    }

    private JsonNode previewOtp(OtpFile file, String choices, String token) throws Exception {
        HttpResponse<String> response = upload("/api/statements/preview", file.bytes(), choices, token);
        assertEquals(200, response.statusCode(), response.body());
        return json.readTree(response.body());
    }

    private int saveOtp(OtpFile file, String choices, String token) throws Exception {
        HttpResponse<String> response = upload("/api/statements", file.bytes(), choices, token);
        assertEquals(200, response.statusCode(), response.body());
        return json.readTree(response.body()).path("saved").asInt();
    }

    @Test
    void anOtpStatementIsSavedWithTheBalanceTheUserGives() throws Exception {
        String token = signUp();

        JsonNode preview = previewOtp(december(), null, token);
        assertFalse(preview.path("rowsMayBeMissing").asBoolean());
        JsonNode section = preview.path("sections").get(0);
        assertEquals("OTP", section.path("bank").asText());
        assertEquals("2026-12-10", section.path("balanceDay").asText());
        assertFalse(section.path("dayOver").asBoolean());
        assertTrue(section.path("expectedBalance").isNull());
        assertTrue(section.path("parts").get(0).path("brokenRow").isNull());
        assertEquals("2026-12-02", section.path("parts").get(0).path("rows").get(0).path("day").asText());

        assertEquals("Type in the balance of the account", error(upload("/api/statements", december().bytes(), newOtp("null"), token)));
        assertEquals("The balance is not valid", error(upload("/api/statements", december().bytes(), newOtp("1e15"), token)));
        assertEquals("The balance is not valid", error(upload("/api/statements", december().bytes(), newOtp("1.005"), token)));
        assertEquals("The balance is not valid", error(upload("/api/statements", december().bytes(), newOtp("1e2147483647"), token)));
        assertEquals(3, saveOtp(december(), newOtp("12000.5"), token));

        JsonNode account = get("/api/bank-accounts", token).get(0);
        assertEquals("OTP", account.path("bank").asText());
        assertEquals(12000.5, account.path("available").asDouble());
        assertEquals(0, account.path("differences").size());
        JsonNode rows = get("/api/transactions", token).path("transactions");
        assertEquals(List.of("TRANSFER", "FEE", "CARD"), rows.findValuesAsText("kind"));
        assertEquals("Bean Cafe", rows.get(2).path("shop").asText());
    }

    @Test
    void theOtpAccountIsRecognisedAndTheExpectedBalanceShown() throws Exception {
        String token = signUp();
        saveOtp(december(), newOtp("12000"), token);
        long account = onlyAccount(token);

        JsonNode section = previewOtp(later(), null, token).path("sections").get(0);
        assertEquals(account, section.path("accountId").asLong());
        assertEquals(11500, section.path("expectedBalance").asDouble());
        assertEquals(List.of("SAVED", "NEW"), statuses(section.path("parts").get(0)));

        assertEquals(1, saveOtp(later(), intoOtp(account, "11200"), token));
        JsonNode saved = get("/api/bank-accounts", token).get(0);
        assertEquals(11200, saved.path("available").asDouble());
        assertEquals("2026-12-20", saved.path("differences").get(0).path("day").asText());
        assertEquals(-300, saved.path("differences").get(0).path("amount").asDouble());
        // the difference is not a transaction
        assertEquals(4, get("/api/transactions", token).path("transactions").size());

        long newest = get("/api/statements", token).get(0).path("id").asLong();
        assertEquals(204, send(to("/api/statements/" + newest).DELETE(), token).statusCode());
        JsonNode undone = get("/api/bank-accounts", token).get(0);
        assertEquals(12000, undone.path("available").asDouble());
        assertEquals(0, undone.path("differences").size());
        assertEquals(204, send(to("/api/bank-accounts/" + account).DELETE(), token).statusCode());
        assertEquals(0, get("/api/bank-accounts", token).size());
    }

    @Test
    void anOtpStatementGoesOnlyToItsOwnAccount() throws Exception {
        String token = signUp();
        saveOtp(december(), newOtp("12000"), token);
        long account = onlyAccount(token);
        // both sides of a transfer between two own accounts can have the same id
        OtpFile other = new OtpFile().account("1177300033334444").row("3", "2026-12-05", "AZONNALI FIZETÉS", "X", "-3000.0");

        assertEquals("NEW", statuses(previewOtp(other, null, token).path("sections").get(0).path("parts").get(0)).get(0));
        assertEquals("This statement is of another account", error(upload("/api/statements/preview", other.bytes(), intoOtp(account, "1"), token)));
        assertEquals("This account is already saved as Salary", error(upload("/api/statements", later().bytes(), newOtp("1"), token)));
        assertEquals("This statement is of another account", error(upload("/api/statements", HEADER + COFFEE, into(account), token)));
        save(HEADER + COFFEE, NEW_CURRENT, token);
        long revolut = get("/api/bank-accounts", token).get(1).path("id").asLong();
        assertEquals("This statement is of another account", error(upload("/api/statements", other.bytes(), intoOtp(revolut, "1"), token)));
        assertEquals(1, saveOtp(other, newOtp("1"), token));

        // another user can have the same account, for example a joint one
        assertTrue(previewOtp(december(), null, signUp()).path("sections").get(0).path("accountId").isNull());
    }

    @Test
    void aRowBookedAfterTheExportIsNotCountedTwice() throws Exception {
        String token = signUp();
        // exported a day later, so the balance the user gives already has the late row
        saveOtp(december().exported("2026-12-11"), newOtp("12000"), token);
        OtpFile withLateRow = new OtpFile().lastDay("2026-12-20").row("9", "2026-12-10", OtpFile.CARD, "Late Shop", "-500.0");

        assertEquals(12000, previewOtp(withLateRow, null, token).path("sections").get(0).path("expectedBalance").asDouble());
    }

    @Test
    void aFilteredOtpStatementIsMarked() throws Exception {
        assertTrue(previewOtp(december().filter("dátumtól: 2026-12-01\nösszegtől: 5"), null, signUp())
                .path("rowsMayBeMissing").asBoolean());
    }

    @Test
    void nothingPrivateOfAnOtpStatementIsSavedOrLogged(CapturedOutput output) throws Exception {
        String token = signUp();
        OtpFile file = new OtpFile()
                .row("987654321987654321", "2026-12-05 10:00:00", "2026-12-05", "AZONNALI FIZETÉS", "Invented Person", "117730009999888800000000", "Private message", "77.0")
                .row("987654321987654322", "2026-12-04", "KÉSZPÉNZFELVÉT ATM-BŐL", "Invented Machine", "-1.0")
                .row("987654321987654323", "2026-12-03", OtpFile.CARD, "REVOLUT**1234*", "-2.0");
        previewOtp(file, null, token);
        saveOtp(file, newOtp("7654321.5"), token);
        get("/api/bank-accounts", token);

        String saved = jdbc.queryForList("select * from bank_transaction").toString()
                + jdbc.queryForList("select * from bank_account") + jdbc.queryForList("select * from confirmed_balance")
                + jdbc.queryForList("select * from statement_import") + jdbc.queryForList("select * from pocket");
        for (String secret : List.of("Invented", "Private message", "11773000", "1234*", "987654321987")) {
            assertFalse(saved.contains(secret), secret);
            assertFalse(output.getAll().contains(secret), secret);
        }
        assertFalse(output.getAll().contains("7654321.5"));
        assertTrue(saved.contains("REVOLUT"));
    }
}
