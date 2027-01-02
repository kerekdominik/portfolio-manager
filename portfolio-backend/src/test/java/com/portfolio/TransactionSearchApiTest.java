package com.portfolio;

import com.fasterxml.jackson.databind.JsonNode;
import com.portfolio.entity.ExchangeRate;
import com.portfolio.repository.ExchangeRateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;

import java.math.BigDecimal;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Searching, filtering and sorting the saved transactions. All statements here are invented. */
class TransactionSearchApiTest extends StatementApiSupport {

    private static final String EUROS = """
            [{"currency":"EUR","newName":"Euros","joint":false}]""";

    @Autowired
    private ExchangeRateRepository rates;

    @BeforeEach
    void setUp() {
        rates.deleteAll();
        rates.save(new ExchangeRate(LocalDate.parse("2026-12-02"), "HUF", new BigDecimal("400")));
    }

    private static String row(String type, String day, String description, String amount, String currency) {
        return "%s,Current,%s 08:00:00,%s 08:00:00,%s,%s,0.00,%s,COMPLETED,0.00%n".formatted(type, day, day, description, amount, currency);
    }

    /** Six transactions on two accounts. The euros of 1 December are from before the first exchange rate. */
    private String withTwoAccounts() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER
                + row("Card Payment", "2026-12-01", "Corner Market", "-2500.00", "HUF")
                + row("Card Payment", "2026-12-03", "Árvácska Összegző", "-900.00", "HUF")
                + row("Transfer", "2026-12-05", "Payment from Bean Works Ltd.", "8000.00", "HUF")
                + row("Transfer", "2026-12-07", "To Invented Person", "-4000.00", "HUF"), NEW_CURRENT, token);
        saveConfirmed(HEADER
                + row("Card Payment", "2026-12-01", "Early Bakery", "-3.00", "EUR")
                + row("Card Payment", "2026-12-04", "Bean Cafe", "-15.00", "EUR"), EUROS, token);
        return token;
    }

    private static List<String> names(JsonNode page) {
        assertEquals(page.path("transactions").size(), page.path("found").asInt());
        return StreamSupport.stream(page.path("transactions").spliterator(), false)
                .map(one -> one.path("shop").isNull() ? one.path("partner").asText() : one.path("shop").asText()).toList();
    }

    private List<String> listed(String filters, String token) throws Exception {
        return names(get("/api/transactions?" + filters, token));
    }

    private int status(String filters, String token) throws Exception {
        return send(to("/api/transactions?" + filters).GET(), token).statusCode();
    }

    private long category(String standard, String token) throws Exception {
        return StreamSupport.stream(get("/api/categories", token).spliterator(), false)
                .filter(category -> category.path("standard").asText().equals(standard)).findFirst().orElseThrow().path("id").asLong();
    }

    private long id(String shop, String token) throws Exception {
        return StreamSupport.stream(get("/api/transactions", token).path("transactions").spliterator(), false)
                .filter(one -> one.path("shop").asText().equals(shop)).findFirst().orElseThrow().path("id").asLong();
    }

    @Test
    void filtersCanBeCombinedAndTheNumberFoundIsGiven() throws Exception {
        String token = withTwoAccounts();
        long euros = StreamSupport.stream(get("/api/bank-accounts", token).spliterator(), false)
                .filter(account -> account.path("name").asText().equals("Euros")).findFirst().orElseThrow().path("id").asLong();

        assertEquals(6, get("/api/transactions", token).path("found").asInt());
        assertEquals(List.of("Bean Works Ltd.", "Bean Cafe", "Árvácska Összegző"), listed("from=2026-12-03&to=2026-12-05", token));
        assertEquals(List.of("Bean Works Ltd."), listed("direction=IN", token));
        // without the sign, in the currency of the account
        assertEquals(List.of("I*** P***", "Corner Market"), listed("direction=OUT&smallest=2500&largest=4000", token));
        assertEquals(List.of("Early Bakery"), listed("account=" + euros + "&largest=3", token));
        assertEquals(List.of(), listed("direction=IN&to=2026-12-04", token));
    }

    @Test
    void theNumberFoundIsOfAllPages() throws Exception {
        String token = signUp();
        StringBuilder file = new StringBuilder(HEADER);
        for (int i = 0; i < 101; i++) {
            file.append(COFFEE.replace("08:00:00", "08:%02d:%02d".formatted(i / 60, i % 60)));
        }
        saveConfirmed(file.toString(), NEW_CURRENT, token);

        List<Long> ids = new ArrayList<>();
        for (int page = 0; page < 2; page++) {
            JsonNode found = get("/api/transactions?sort=LARGEST&direction=OUT&page=" + page, token);
            assertEquals(101, found.path("found").asInt());
            assertEquals(page == 0, found.path("more").asBoolean());
            found.path("transactions").forEach(one -> ids.add(one.path("id").asLong()));
        }
        // all have the same amount, and none is repeated or left out
        assertEquals(101, ids.stream().distinct().count());
    }

    @Test
    void aCategoryFindsWhatTheListShowsWithIt() throws Exception {
        String token = withTwoAccounts();
        long groceries = category("GROCERIES", token);
        for (String shop : List.of("Corner Market", "Bean Cafe")) {
            assertEquals(200, put("/api/transactions/" + id(shop, token) + "/category",
                    "{\"categoryId\":%d,\"all\":false}".formatted(groceries), token).statusCode());
        }
        // a pair goes before the category it was given
        long sent = get("/api/transactions?from=2026-12-07", token).path("transactions").get(0).path("id").asLong();
        put("/api/transactions/" + sent + "/category", "{\"categoryId\":%d,\"all\":false}".formatted(groceries), token);
        assertEquals(3, listed("category=" + groceries, token).size());
        saveConfirmed(HEADER + row("Transfer", "2026-12-07", "From Invented Person", "4000.00", "HUF"),
                NEW_CURRENT.replace("Everyday", "Second"), token);

        assertEquals(List.of("Bean Cafe", "Corner Market"), listed("category=" + groceries, token));
        assertEquals(2, listed("category=" + category("OWN_TRANSFER", token), token).size());
        assertEquals(List.of(), listed("withoutCategory=true&category=" + groceries, token));
    }

    @Test
    void sortsByDateOrByTheAmountInTheMainCurrency() throws Exception {
        String token = withTwoAccounts();

        List<String> newestFirst = new ArrayList<>(listed("", token));
        assertEquals("I*** P***", newestFirst.get(0));
        Collections.reverse(newestFirst);
        assertEquals(newestFirst, listed("sort=OLDEST", token));
        assertEquals(List.of("Bean Works Ltd.", "Bean Cafe", "I*** P***", "Corner Market", "Árvácska Összegző", "Early Bakery"),
                listed("sort=LARGEST", token));
        assertEquals(List.of("Árvácska Összegző", "Corner Market", "I*** P***", "Bean Cafe", "Bean Works Ltd.", "Early Bakery"),
                listed("sort=SMALLEST", token));
    }

    @Test
    void refusesChoicesThatDoNotFit() throws Exception {
        String token = withTwoAccounts();

        for (String wrong : List.of("from=2026-12-05&to=2026-12-04", "from=2026-02-30", "smallest=-1", "largest=x",
                "smallest=5&largest=4", "sort=BEST", "direction=UP", "page=-1", "account=x", "smallest=1e99")) {
            assertEquals(400, status(wrong, token), wrong);
        }
        assertEquals(404, status("category=999999", token));
        assertEquals(404, status("category=" + createdCategory(signUp()), token));
        assertEquals(200, status("category=" + createdCategory(token), token));
    }

    private HttpResponse<String> search(String filters, String body, String token) throws Exception {
        return send(to("/api/transactions/search?" + filters).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)), token);
    }

    private List<String> searched(String text, String token) throws Exception {
        HttpResponse<String> response = search("", "{\"text\":\"%s\"}".formatted(text), token);
        assertEquals(200, response.statusCode(), response.body());
        return names(json.readTree(response.body()));
    }

    @Test
    void findsShopsAndPartnersWhateverTheCapitalLettersAndAccents() throws Exception {
        String token = withTwoAccounts();

        assertEquals(List.of("Árvácska Összegző"), searched("osszeg", token));
        assertEquals(List.of("Árvácska Összegző"), searched("  ÁRVACSKA   össz ", token));
        assertEquals(List.of("Bean Works Ltd.", "Bean Cafe"), searched("bEáN", token));
        assertEquals(List.of("I*** P***"), searched("i*** p", token));
        assertEquals(List.of(), searched("Invented", token));
        assertEquals(6, searched(" ", token).size());
        assertEquals(List.of(), searched("bean", signUp()));
    }

    @Test
    void findsPocketsAndCategoriesAndKeepsTheFilters() throws Exception {
        String token = signUp();
        save(WITH_POCKETS, NEW_CURRENT, token);
        long groceries = category("GROCERIES", token);
        put("/api/transactions/" + id("Bean Cafe", token) + "/category", "{\"categoryId\":%d,\"all\":false}".formatted(groceries), token);

        assertEquals(1, searched("HOLI", token).size());
        // the names of the default categories are only known on the screen, so it says which ones have the text in their name
        String body = "{\"text\":\"grocer\",\"categories\":[%d]}".formatted(groceries);
        assertEquals(List.of("Bean Cafe"), names(json.readTree(search("direction=OUT", body, token).body())));
        assertEquals(List.of(), names(json.readTree(search("direction=IN", body, token).body())));
    }

    @Test
    void doesNotTellWhoElsePaidIntoAJointAccount() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + row("Transfer", "2026-12-05", "Payment from Bean Works Ltd.", "8000.00", "HUF"),
                NEW_CURRENT.replace("false", "true"), token);

        assertEquals(List.of(), searched("bean", token));
    }

    @Test
    void nothingThatIsSearchedForIsLogged(CapturedOutput output) throws Exception {
        String token = withTwoAccounts();

        searched("Hushed words", token);
        HttpResponse<String> tooLong = search("", "{\"text\":\"Hushed words%s\"}".formatted("x".repeat(100)), token);

        assertEquals("The text is too long", error(tooLong));
        assertFalse(output.getAll().contains("Hushed"));
        assertFalse(output.getAll().contains("Corner Market"));
        assertEquals(401, search("", "{\"text\":\"x\"}", null).statusCode());
    }

    @Test
    void findsLettersThatAreMoreThanAnAccent() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER
                + row("Card Payment", "2026-12-01", "Łódź Market", "-1.00", "HUF")
                + row("Card Payment", "2026-12-02", "Smørrebrød Æble", "-1.00", "HUF")
                + row("Card Payment", "2026-12-03", "Đuro Großmarkt", "-1.00", "HUF"), NEW_CURRENT, token);

        assertEquals(List.of("Łódź Market"), searched("lodz", token));
        assertEquals(List.of("Smørrebrød Æble"), searched("SMORREBROD AEBLE", token));
        assertEquals(List.of("Đuro Großmarkt"), searched("duro gross", token));
        assertEquals(List.of("Đuro Großmarkt"), searched("ĐURO GROß", token));
    }

    @Test
    void aMoveBetweenTwoPocketsIsListedOnBothSides() throws Exception {
        String token = signUp();
        String move = "Transfer,Savings,2026-12-08 09:00:00,2026-12-08 09:00:00,%s,%s,0.00,HUF,COMPLETED,0.00%n";
        saveConfirmed(HEADER + COFFEE + move.formatted("Pocket Withdrawal", "-200.00")
                + move.formatted("To pocket HUF Car from HUF Holiday", "200.00"), NEW_CURRENT, token);

        JsonNode moves = get("/api/transactions?from=2026-12-08", token).path("transactions");

        assertEquals(List.of("BETWEEN_POCKETS", "BETWEEN_POCKETS"), moves.findValuesAsText("move"));
    }

    @Test
    void nothingOfAnUnreadableSearchIsLogged(CapturedOutput output) throws Exception {
        String token = signUp();

        for (String unreadable : List.of("Hushed", "{\"text\":Hushed}", "{\"text\":\"Hushed", "{\"text\":{\"Hushed\":1}}",
                "{\"categories\":[\"Hushed\"]}", "")) {
            HttpResponse<String> refused = search("", unreadable, token);
            assertEquals(400, refused.statusCode(), unreadable);
            assertFalse(refused.body().contains("Hushed"), refused.body());
        }
        assertFalse(output.getAll().contains("Hushed"));
    }

    private long createdCategory(String token) throws Exception {
        return json.readTree(send(to("/api/categories").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"name":"Pets","type":"SPENDING","fixed":false}""")), token).body()).path("id").asLong();
    }

    @Test
    void aCategoryFindsItsSubcategoriesToo() throws Exception {
        String token = withTwoAccounts();
        long groceries = category("GROCERIES", token);
        long bakery = subcategory("Bakery", groceries, token);
        for (String shop : List.of("Corner Market", "Early Bakery")) {
            put("/api/transactions/" + id(shop, token) + "/category",
                    "{\"categoryId\":%d,\"all\":false}".formatted(shop.equals("Early Bakery") ? bakery : groceries), token);
        }

        assertEquals(2, listed("category=" + groceries, token).size());
        assertEquals(List.of("Early Bakery"), listed("category=" + bakery, token));
        assertEquals(List.of("Early Bakery"), names(json.readTree(search("category=" + groceries, "{\"text\":\"early\"}", token).body())));
        String stranger = signUp();
        assertEquals(404, status("category=" + bakery, stranger));
        assertEquals(200, status("category=" + groceries, stranger));
    }
}
