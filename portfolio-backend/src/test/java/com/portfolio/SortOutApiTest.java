package com.portfolio;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.system.CapturedOutput;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Arrays;
import java.util.List;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sorting out categories by shop and partner, and what is remembered. All statements here are invented. */
class SortOutApiTest extends StatementApiSupport {

    private static final String ACCOUNT = "[{\"currency\":\"%s\",\"newName\":\"%s\",\"joint\":%b}]";

    private static final String SUGGESTED = "/api/uncategorised/suggested";

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        token = signUp();
    }

    private static String card(String day, String shop, String amount) {
        return row("Card Payment", day, shop, amount, "HUF");
    }

    private static String transfer(String day, String text, String amount) {
        return row("Transfer", day, text, amount, "HUF");
    }

    private static String row(String type, String day, String text, String amount, String currency) {
        return "%s,Current,%s 08:00:00,%s 08:00:00,%s,%s,0.00,%s,COMPLETED,1.00".formatted(type, day, day, text, amount, currency) + "\n";
    }

    private void saved(String... rows) throws Exception {
        saveConfirmed(HEADER + String.join("", rows), NEW_CURRENT, token);
    }

    private JsonNode lines(String query) throws Exception {
        return get("/api/uncategorised" + query, token).path("lines");
    }

    private JsonNode lines() throws Exception {
        return lines("");
    }

    private long standard(String key) throws Exception {
        return StreamSupport.stream(get("/api/categories", token).spliterator(), false)
                .filter(category -> category.path("standard").asText().equals(key)).findFirst().orElseThrow().path("id").asLong();
    }

    private HttpResponse<String> choose(String choice, JsonNode... lines) throws Exception {
        List<Long> ids = Arrays.stream(lines).map(line -> line.path("transactionId").asLong()).toList();
        return put("/api/uncategorised", "{\"transactionIds\":%s,%s}".formatted(ids, choice), token);
    }

    private String chosen(String choice, JsonNode... lines) throws Exception {
        HttpResponse<String> response = choose(choice, lines);
        assertEquals(200, response.statusCode(), response.body());
        return response.body();
    }

    private HttpResponse<String> confirm(JsonNode... lines) throws Exception {
        return put(SUGGESTED, "{\"transactionIds\":%s}".formatted(Arrays.stream(lines).map(line -> line.path("transactionId").asLong()).toList()), token);
    }

    private String confirmed(JsonNode... lines) throws Exception {
        HttpResponse<String> response = confirm(lines);
        assertEquals(200, response.statusCode(), response.body());
        return response.body();
    }

    private void undo(String before) throws Exception {
        assertEquals(204, put("/api/uncategorised/undo", before, token).statusCode());
    }

    private static String category(long id) {
        return "\"categoryId\":" + id;
    }

    /** The category of each transaction, the newest first. */
    private List<Long> categories() throws Exception {
        return StreamSupport.stream(get("/api/transactions", token).path("transactions").spliterator(), false)
                .map(one -> one.path("categoryId").isNull() ? null : one.path("categoryId").asLong()).toList();
    }

    private JsonNode remembered() throws Exception {
        return get("/api/remembered-categories", token);
    }

    private JsonNode previewed(String row) throws Exception {
        return part(preview(HEADER + row, null, token), 0).path("rows").get(0);
    }

    @Test
    void eachShopPartnerAndKindIsOneLineWithTheMostTransactionsFirst() throws Exception {
        saved(card("2026-12-01", "Bean Cafe", "-900.00"), card("2026-12-02", "Bean Cafe", "-100.00"), card("2026-12-03", "Bean Cafe", "200.00"),
                transfer("2026-12-04", "To Invented Person", "-5000.00"), transfer("2026-12-05", "To Invented Person", "-1000.00"),
                transfer("2026-12-06", "Transfer from Invented Person", "300.00"));

        JsonNode lines = lines();

        assertEquals(List.of("SHOP", "PARTNER_SENT", "PARTNER_RECEIVED"), lines.findValuesAsText("rememberedBy"));
        JsonNode cafe = lines.get(0);
        assertEquals("Bean Cafe", cafe.path("shop").asText());
        assertEquals("2026-12-03", cafe.path("lastDay").asText());
        assertEquals(List.of("200.0", "-100.0", "-900.0"), cafe.path("transactions").findValuesAsText("amount"));
        assertEquals("Everyday", cafe.path("transactions").get(0).path("accountName").asText());
        assertEquals(1, cafe.path("totals").size());
        assertEquals("HUF", cafe.path("totals").get(0).path("currency").asText());
        assertEquals(-800, cafe.path("totals").get(0).path("amount").asInt());
        assertEquals(-6000, lines.get(1).path("totals").get(0).path("amount").asInt());
        assertTrue(lines.get(1).path("shop").isNull());
        assertEquals("TRANSFER", lines.get(1).path("kind").asText());
        assertFalse(lines.toString().toLowerCase().contains("hash"));
    }

    @Test
    void totalsAreGivenPerCurrencyAndConvertedForSorting() throws Exception {
        jdbc.update("delete from exchange_rate");
        jdbc.update("insert into exchange_rate (rate_day, currency, rate) values ('2026-12-01', 'HUF', 400)");
        jdbc.update("insert into exchange_rate (rate_day, currency, rate) values ('2026-12-01', 'USD', 1.25)");
        saved(card("2026-12-01", "Bean Cafe", "-900.00"));
        saveConfirmed(HEADER + row("Card Payment", "2026-12-02", "Bean Cafe", "-10.00", "EUR"), ACCOUNT.formatted("EUR", "Euros", false), token);

        JsonNode cafe = lines().get(0);

        assertEquals(List.of("EUR", "HUF"), cafe.path("totals").findValuesAsText("currency"));
        assertEquals(-4900, cafe.path("converted").asInt());
    }

    @Test
    void onlyThePeriodAndTheAccountAskedForAreShown() throws Exception {
        saved(card("2026-11-30", "Old Shop", "-1.00"), card("2026-12-01", "First Shop", "-1.00"), card("2026-12-31", "Last Shop", "-1.00"));
        saveConfirmed(HEADER + row("Card Payment", "2026-12-02", "Euro Shop", "-10.00", "EUR"), ACCOUNT.formatted("EUR", "Euros", false), token);
        saveConfirmed(HEADER + row("Card Payment", "2026-12-02", "Our Shop", "-10.00", "USD"), ACCOUNT.formatted("USD", "Ours", true), token);
        JsonNode accounts = get("/api/bank-accounts", token);

        assertEquals(4, lines().size());
        assertEquals(List.of("Last Shop", "Euro Shop", "First Shop"), lines("?from=2026-12-01&to=2026-12-31").findValuesAsText("shop"));
        assertEquals(List.of("Euro Shop"), lines("?account=" + accounts.get(1).path("id").asLong()).findValuesAsText("shop"));
        assertEquals(404, send(to("/api/uncategorised?account=" + accounts.get(2).path("id").asLong()).GET(), token).statusCode());
        assertEquals(400, send(to("/api/uncategorised?from=2026-12-02&to=2026-12-01").GET(), token).statusCode());
        assertEquals(200, send(to("/api/uncategorised?from=0001-01-01&to=9999-12-31").GET(), token).statusCode());
        assertEquals(0, get("/api/uncategorised", signUp()).path("lines").size());
    }

    @Test
    void ownTransfersAndMovesBetweenPocketsAreLeftOut() throws Exception {
        save(WITH_POCKETS, NEW_CURRENT, token);

        assertEquals(List.of("PARTNER_RECEIVED", "PARTNER_SENT", "SHOP"), lines().findValuesAsText("rememberedBy"));
    }

    @Test
    void aChoiceCountsForThePastAndTheFutureButNotForWhatHasACategory() throws Exception {
        long eatingOut = standard("EATING_OUT");
        long groceries = standard("GROCERIES");
        saved(card("2025-01-01", "Bean Cafe", "-1.00"), card("2026-12-01", "Bean Cafe", "-2.00"), card("2026-12-02", "Bean Cafe", "-3.00"));
        JsonNode newest = lines().get(0);
        // one of them is something else
        chosen(category(groceries) + ",\"onlyThese\":true", newest);
        assertEquals(0, remembered().size());

        chosen(category(eatingOut), lines("?from=2026-01-01").get(0));

        assertEquals(List.of(groceries, eatingOut, eatingOut), categories());
        assertEquals(0, lines().size());
        assertEquals(eatingOut, previewed(card("2026-12-20", "Bean Cafe", "-4.00")).path("categoryId").asLong());
    }

    @Test
    void moneySentAndMoneyReceivedAreRememberedSeparately() throws Exception {
        long housing = standard("HOUSING");
        saved(transfer("2026-12-01", "To Invented Person", "-5000.00"), transfer("2026-12-02", "Transfer from Invented Person", "300.00"));

        chosen(category(housing), lines().get(1));

        assertEquals(Arrays.asList(null, housing), categories());
        assertEquals(housing, previewed(transfer("2026-12-20", "To Invented Person", "-7.00")).path("categoryId").asLong());
        assertTrue(previewed(transfer("2026-12-20", "Transfer from Invented Person", "7.00")).path("categoryId").isNull());
    }

    @Test
    void severalLinesGetOneCategoryTogetherAndUndoRestoresAllOfThem() throws Exception {
        saved(card("2026-12-01", "Bean Cafe", "-1.00"), card("2026-12-02", "Tea House", "-2.00"), card("2026-12-03", "Other Shop", "-3.00"));
        JsonNode lines = lines();
        long eatingOut = standard("EATING_OUT");

        String before = chosen(category(eatingOut), lines.get(1), lines.get(2));
        assertEquals(Arrays.asList(null, eatingOut, eatingOut), categories());
        assertEquals(2, remembered().size());

        undo(before);
        assertEquals(Arrays.asList(null, null, null), categories());
        assertEquals(0, remembered().size());
        assertEquals(lines, lines());
    }

    @Test
    void undoRestoresWhatWasRememberedBefore() throws Exception {
        long eatingOut = standard("EATING_OUT");
        long groceries = standard("GROCERIES");
        saved(card("2026-12-01", "Bean Cafe", "-1.00"));
        chosen(category(eatingOut), lines().get(0));
        // a remembered category does not keep a transaction from having none
        jdbc.update("update bank_transaction set category_id = null where shop = 'Bean Cafe'");

        String before = chosen(category(groceries), lines().get(0));
        assertEquals(groceries, remembered().get(0).path("categoryId").asLong());
        undo(before);

        assertEquals(eatingOut, remembered().get(0).path("categoryId").asLong());
        assertEquals(1, lines().size());
        // and only for the user who chose
        String other = signUp();
        assertEquals(204, put("/api/uncategorised/undo", before, other).statusCode());
        assertEquals(1, lines().size());
        assertEquals(0, get("/api/remembered-categories", other).size());
    }

    @Test
    void anInvestmentNeedsThePlaceItWentTo() throws Exception {
        saved(transfer("2026-12-01", "To Invented Broker", "-5000.00"));
        long investing = standard("INVESTING");

        assertEquals("Say whether it went to IBKR or to Manual", error(choose(category(investing), lines().get(0))));
        String before = chosen(category(investing) + ",\"investedIn\":\"IBKR\"", lines().get(0));
        assertEquals("IBKR", remembered().get(0).path("investedIn").asText());
        assertEquals(0, lines().size());
        undo(before);

        // one that was never asked has a category, so it stays an investment
        jdbc.update("update bank_transaction set category_id = ? where kind = 'TRANSFER' and id = ?", investing,
                lines().get(0).path("transactionId").asLong());
        assertEquals(0, lines().size());
        assertEquals(1, get("/api/transactions?withoutCategory=true", token).path("transactions").size());
    }

    @Test
    void whatIsDecidedEachTimeLeavesTheListAndIsNeverFilledIn() throws Exception {
        saved(card("2026-12-01", "Everything Shop", "-1.00"), card("2026-12-02", "Everything Shop", "-2.00"));

        String before = chosen("\"decideEachTime\":true", lines().get(0));

        JsonNode all = get("/api/uncategorised", token);
        assertEquals(0, all.path("lines").size());
        assertEquals(2, all.path("others").asInt());
        assertEquals(2, get("/api/cashflow", token).path("withoutCategory").asInt());
        JsonNode next = previewed(card("2026-12-20", "Everything Shop", "-4.00"));
        assertTrue(next.path("categoryId").isNull());
        assertTrue(next.path("decideEachTime").asBoolean());
        assertTrue(get("/api/transactions", token).path("transactions").get(0).path("decideEachTime").asBoolean());
        assertTrue(remembered().get(0).path("decideEachTime").asBoolean());

        undo(before);
        assertEquals(1, lines().size());
        assertEquals(0, remembered().size());
        assertFalse(get("/api/transactions", token).path("transactions").get(0).path("decideEachTime").asBoolean());
    }

    @Test
    void aTopUpOfRevolutCanBeDecidedEachTimeAsWell() throws Exception {
        String account = "[{\"currency\":\"HUF\",%s,\"balance\":%d}]";
        OtpFile first = new OtpFile().row("3", "2026-12-05", OtpFile.CARD, "Revolut**1234*", "-100.0");
        assertEquals(200, upload("/api/statements", first.bytes(), account.formatted("\"newName\":\"Salary\"", 1000), token).statusCode());
        long id = get("/api/transactions", token).path("transactions").get(0).path("id").asLong();
        assertEquals(List.of(standard("OWN_TRANSFER")), categories());
        put("/api/transactions/" + id + "/category", "{" + category(standard("OTHER")) + ",\"all\":true}", token);
        assertEquals(204, put("/api/remembered-categories/" + remembered().get(0).path("id").asLong(), "{\"decideEachTime\":true}", token).statusCode());

        OtpFile next = new OtpFile().row("4", "2026-12-06", OtpFile.CARD, "Revolut**1234*", "-200.0");
        HttpResponse<String> response = upload("/api/statements?confirmed=true", next.bytes(), account.formatted("\"accountId\":" + onlyAccount(token), 800), token);

        assertEquals(200, response.statusCode(), response.body());
        assertEquals(Arrays.asList(null, standard("OTHER")), categories());
    }

    @Test
    void undoForgetsWhatWasRememberedIfThatCategoryIsDeleted() throws Exception {
        saved(card("2026-12-01", "Bean Cafe", "-1.00"));
        long pets = json.readTree(send(to("/api/categories").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"name\":\"Pets\",\"type\":\"SPENDING\"}")), token).body()).path("id").asLong();
        chosen(category(pets), lines().get(0));
        jdbc.update("update bank_transaction set category_id = null where shop = 'Bean Cafe'");
        String before = chosen(category(standard("GROCERIES")), lines().get(0));
        assertEquals(204, send(to("/api/categories/" + pets).DELETE(), token).statusCode());

        undo(before);

        assertEquals(1, lines().size());
        assertEquals(0, remembered().size());
    }

    @Test
    void onlyShopsAndPartnersCanBeDecidedEachTime() throws Exception {
        OtpFile file = new OtpFile().row("3", "2026-12-05", "HAVI CSOMAGDÍJ", "Bank", "-100.0");
        assertEquals(200, upload("/api/statements", file.bytes(), """
                [{"currency":"HUF","newName":"Salary","balance":1}]""", token).statusCode());
        JsonNode fees = lines().get(0);
        assertEquals("KIND", fees.path("rememberedBy").asText());
        assertEquals("FEE", fees.path("kind").asText());

        assertEquals(400, choose("\"decideEachTime\":true", fees).statusCode());
        assertEquals(400, choose("\"decideEachTime\":true,\"onlyThese\":true", fees).statusCode());
        assertEquals(400, choose("\"onlyThese\":true", fees).statusCode());
        chosen(category(standard("OTHER")), fees);
        long id = remembered().get(0).path("id").asLong();
        assertEquals(400, put("/api/remembered-categories/" + id, "{\"decideEachTime\":true}", token).statusCode());
    }

    @Test
    void aChoiceIsRefusedForWhatIsNoLongerInTheList() throws Exception {
        saved(card("2026-12-01", "Bean Cafe", "-1.00"));
        JsonNode line = lines().get(0);
        String choice = "{\"transactionIds\":[%d],\"categoryId\":%d}".formatted(line.path("transactionId").asLong(), standard("OTHER"));

        assertEquals(409, put("/api/uncategorised", choice, signUp()).statusCode());
        assertEquals(400, put("/api/uncategorised", "{\"transactionIds\":[],\"categoryId\":1}", token).statusCode());
        assertEquals(400, put("/api/uncategorised", "{\"transactionIds\":[null],\"categoryId\":1}", token).statusCode());
        assertEquals(404, choose(category(999_999), line).statusCode());
        assertEquals(200, put("/api/uncategorised", choice, token).statusCode());
        assertEquals(409, put("/api/uncategorised", choice, token).statusCode());
    }

    @Test
    void whatIsRememberedCanBeChangedAndForgotten(CapturedOutput output) throws Exception {
        long eatingOut = standard("EATING_OUT");
        long groceries = standard("GROCERIES");
        long other = standard("OTHER");
        saved(card("2026-12-01", "Bean Cafe", "-1.00"), card("2026-12-02", "Bean Cafe", "-2.00"), transfer("2026-12-03", "To Invented Person", "-5.00"));
        chosen(category(other) + ",\"onlyThese\":true", lines().get(0));
        lines().forEach(line -> {
            try {
                chosen(category(eatingOut), line);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });

        JsonNode list = remembered();
        assertEquals(List.of("SHOP", "PARTNER_SENT"), list.findValuesAsText("rememberedBy"));
        JsonNode cafe = list.get(0);
        assertEquals("Bean Cafe", cafe.path("shop").asText());
        assertEquals(2, cafe.path("transactions").asInt());
        JsonNode person = list.get(1);
        assertTrue(person.path("shop").isNull());
        assertEquals("2026-12-03", person.path("lastDay").asText());
        assertEquals(-5, person.path("lastAmount").asInt());
        assertEquals("HUF", person.path("lastCurrency").asText());

        // the one that was given another category keeps it
        String path = "/api/remembered-categories/" + cafe.path("id").asLong();
        assertEquals(204, put(path, "{" + category(groceries) + "}", token).statusCode());
        assertEquals(List.of(eatingOut, other, groceries), categories());
        assertEquals(204, put(path, "{\"decideEachTime\":true}", token).statusCode());
        assertEquals(List.of(eatingOut, other, groceries), categories());
        assertTrue(remembered().get(0).path("decideEachTime").asBoolean());
        assertEquals(400, put(path, "{}", token).statusCode());

        String stranger = signUp();
        assertEquals(404, put(path, "{" + category(groceries) + "}", stranger).statusCode());
        assertEquals(404, send(to(path).DELETE(), stranger).statusCode());
        assertEquals(204, send(to(path).DELETE(), token).statusCode());
        assertEquals(1, remembered().size());
        assertEquals(List.of(eatingOut, other, groceries), categories());
        assertFalse(output.getAll().contains("Bean Cafe"));
        assertFalse(output.getAll().contains("Invented Person"));
    }

    @Test
    void everythingSavedIsShownToRecogniseATransaction() throws Exception {
        String payment = "Card Payment,Current,2026-12-01 08:14:05,2026-12-03 01:00:00,Bean Cafe,-900.00,5.00,HUF,COMPLETED,95.00\n";
        for (JsonNode one : List.of(previewed(payment), savedLine(payment), get("/api/transactions", token).path("transactions").get(0))) {
            assertEquals("2026-12-03", one.path("day").asText());
            assertEquals("2026-12-01T08:14:05", one.path("startedAt").asText());
            assertEquals(5, one.path("fee").asInt());
            assertEquals(95, one.path("balanceAfter").asInt());
        }
    }

    private JsonNode savedLine(String row) throws Exception {
        saved(row);
        return lines().get(0).path("transactions").get(0);
    }

    @Test
    void aPartnerIsShownUnderAShortNameEverywhere(CapturedOutput output) throws Exception {
        saved(transfer("2026-12-01", "To Olga Zsiráf", "-5000.00"), transfer("2026-12-02", "Payment from Minta Kft.", "300.00"));

        assertEquals(List.of("Minta Kft.", "O*** Zs***"), lines().findValuesAsText("partner"));
        assertEquals(List.of("Minta Kft.", "O*** Zs***"), get("/api/transactions", token).path("transactions").findValuesAsText("partner"));
        chosen(category(standard("HOUSING")), lines().get(1));
        assertEquals("O*** Zs***", remembered().get(0).path("partner").asText());
        assertEquals(0, jdbc.queryForObject("select count(*) from bank_transaction where lower(partner_name) like '%olga%'", Integer.class));
        assertFalse(output.getAll().contains("Olga"));
    }

    @Test
    void transactionsSavedEarlierGetTheNameWhenTheirPartnerIsUploadedAgain() throws Exception {
        String first = transfer("2026-11-01", "To Olga Zsiráf", "-1.00");
        String second = transfer("2026-11-02", "Transfer from Olga Zsiráf", "2.00");
        String intoPocket = second.replace("Current", "Savings");
        saved(first, second, intoPocket);
        chosen(category(standard("HOUSING")), lines().get(0));
        List<Long> before = categories();
        jdbc.update("update bank_transaction set partner_name = null");

        assertEquals(2, tree(upload("/api/statements/preview", HEADER + second, null, token)).path("withoutName").asInt());
        String into = into(onlyAccount(token));
        JsonNode again = tree(upload("/api/statements?confirmed=true", HEADER + second, into, token));

        assertEquals(0, again.path("saved").asInt());
        assertEquals(2, again.path("named").asInt());
        assertEquals(before, categories());
        // who put money into the pocket stays without a name
        assertEquals(1, jdbc.queryForObject("select count(*) from bank_transaction where partner_name is null and account_id = ?",
                Integer.class, onlyAccount(token)));
        assertEquals(0, tree(upload("/api/statements?confirmed=true", HEADER + second, into, token)).path("named").asInt());
    }

    @Test
    void anOtpStatementUploadedAgainForTheNamesNeedsNoBalance() throws Exception {
        byte[] file = new OtpFile().row("3", "2026-12-05", "ÁTUTALÁS", "MINTA OLGA", "-100.0").bytes();
        assertEquals(200, upload("/api/statements", file, "[{\"currency\":\"HUF\",\"newName\":\"Salary\",\"balance\":1}]", token).statusCode());
        assertEquals("M*** O***", lines().get(0).path("partner").asText());
        jdbc.update("update bank_transaction set partner_name = null");

        assertEquals(1, tree(upload("/api/statements", file, into(onlyAccount(token)), token)).path("named").asInt());
        assertEquals("M*** O***", lines().get(0).path("partner").asText());
    }

    private JsonNode tree(HttpResponse<String> response) throws Exception {
        assertEquals(200, response.statusCode(), response.body());
        return json.readTree(response.body());
    }

    @Test
    void aWellKnownShopHasASuggestionThatCountsOnlyOnceItIsConfirmed() throws Exception {
        long groceries = standard("GROCERIES");
        saved(card("2026-12-01", "LIDL ÁRUHÁZ 0123 BUDAPEST", "-900.00"), card("2026-12-02", "Aldine Books", "-1.00"),
                transfer("2026-12-03", "To Lidl", "-5.00"));

        JsonNode lines = lines();

        assertEquals(List.of("null", "null", String.valueOf(groceries)), lines.findValuesAsText("suggestedCategoryId"));
        assertEquals(Arrays.asList(null, null, null), categories());
        JsonNode flow = get("/api/cashflow", token);
        assertEquals(3, flow.path("withoutCategory").asInt());
        assertEquals(0, flow.path("moneyOut").asInt());
        assertEquals(0, remembered().size());

        chosen(category(groceries), lines.get(2));
        assertEquals(900, get("/api/cashflow", token).path("moneyOut").asInt());
        assertEquals(2, get("/api/cashflow", token).path("withoutCategory").asInt());
    }

    @Test
    void severalSuggestionsAreConfirmedTogetherAndUndoneTogether() throws Exception {
        long groceries = standard("GROCERIES");
        long transport = standard("TRANSPORT");
        saved(card("2025-01-01", "Lidl", "-1.00"), card("2026-12-01", "Lidl", "-2.00"), card("2026-12-02", "Aldi 12", "-3.00"),
                card("2026-12-03", "MOL 7", "-4.00"));
        JsonNode lines = lines("?from=2026-01-01");

        String before = confirmed(lines.get(0), lines.get(1), lines.get(2));

        assertEquals(List.of(transport, groceries, groceries, groceries), categories());
        assertEquals(3, remembered().size());
        assertEquals(groceries, previewed(card("2026-12-20", "Lidl", "-4.00")).path("categoryId").asLong());

        undo(before);
        assertEquals(Arrays.asList(null, null, null, null), categories());
        assertEquals(0, remembered().size());
        assertEquals(lines, lines("?from=2026-01-01"));
    }

    @Test
    void whatTheUserSaidGoesBeforeASuggestion() throws Exception {
        saved(card("2026-12-01", "Lidl", "-1.00"), card("2026-12-02", "Aldi", "-2.00"), card("2026-12-03", "Bean Cafe", "-3.00"));
        JsonNode lines = lines();
        chosen(category(standard("OTHER")), lines.get(2));
        // a remembered category does not keep a transaction from having none
        jdbc.update("update bank_transaction set category_id = null where shop = 'Lidl'");
        chosen("\"decideEachTime\":true", lines.get(1));

        assertEquals(List.of("Bean Cafe", "Lidl"), lines().findValuesAsText("shop"));
        assertTrue(lines().get(1).path("suggestedCategoryId").isNull());
        // nothing is confirmed if one of them has no suggestion, or none any more
        for (JsonNode line : lines()) {
            HttpResponse<String> response = confirm(line);
            assertEquals(409, response.statusCode());
            assertEquals("Some of these transactions have no suggestion any more", json.readTree(response.body()).path("error").asText());
        }
        assertEquals(409, confirm(lines.get(1)).statusCode());
        assertEquals(2, remembered().size());
    }

    @Test
    void onlyTheUsersOwnSuggestionsCanBeConfirmed() throws Exception {
        saved(card("2026-12-01", "Lidl", "-1.00"));
        String lidl = "{\"transactionIds\":[%d]}".formatted(lines().get(0).path("transactionId").asLong());

        assertEquals(409, put(SUGGESTED, lidl, signUp()).statusCode());
        assertEquals(400, put(SUGGESTED, "{\"transactionIds\":[]}", token).statusCode());
        assertEquals(1, lines().size());
        assertEquals(200, put(SUGGESTED, lidl, token).statusCode());
        assertEquals(409, put(SUGGESTED, lidl, token).statusCode());
    }

    @Test
    void aTopUpOfRevolutGetsNoSuggestion() throws Exception {
        OtpFile file = new OtpFile().row("3", "2026-12-05", OtpFile.CARD, "Revolut*Lidl", "-100.0").row("4", "2026-12-06", OtpFile.CARD, "Lidl", "-5.0");
        assertEquals(200, upload("/api/statements", file.bytes(), "[{\"currency\":\"HUF\",\"newName\":\"Salary\",\"balance\":1}]", token).statusCode());
        jdbc.update("update bank_transaction set category_id = null where shop like 'Revolut%'");

        JsonNode lines = lines();

        assertEquals(List.of("Lidl", "Revolut*Lidl"), lines.findValuesAsText("shop"));
        assertFalse(lines.get(0).path("suggestedCategoryId").isNull());
        assertTrue(lines.get(1).path("suggestedCategoryId").isNull());
    }

    private void savedWith(String categories, String... rows) throws Exception {
        List<JsonNode> known = StreamSupport.stream(get("/api/bank-accounts", token).spliterator(), false).toList();
        HttpResponse<String> response = upload("/api/statements?confirmed=true", HEADER + String.join("", rows),
                known.isEmpty() ? NEW_CURRENT : into(known.get(0).path("id").asLong()), categories, token);
        assertEquals(200, response.statusCode(), response.body());
    }

    private static String confirmed(int row, long category) {
        return "[{\"row\":%d,\"categoryId\":%d,\"all\":true,\"suggested\":true}]".formatted(row, category);
    }

    @Test
    void thePreviewSuggestsACategoryForANewPaymentAtAWellKnownShop() throws Exception {
        long groceries = standard("GROCERIES");
        String known = card("2026-12-01", "Lidl 0123", "-1.00");

        JsonNode row = previewed(known);
        assertEquals(groceries, row.path("suggestedCategoryId").asLong());
        assertTrue(row.path("categoryId").isNull());
        assertTrue(previewed(card("2026-12-01", "Aldine Books", "-1.00")).path("suggestedCategoryId").isNull());
        assertTrue(previewed(transfer("2026-12-01", "To Lidl", "-1.00")).path("suggestedCategoryId").isNull());

        // without the confirmation it is saved without a category
        saved(known);
        assertEquals(Arrays.asList((Long) null), categories());
        assertTrue(previewed(known).path("suggestedCategoryId").isNull());

        chosen("\"decideEachTime\":true", lines().get(0));
        assertTrue(previewed(card("2026-12-02", "Lidl 0123", "-1.00")).path("suggestedCategoryId").isNull());
    }

    @Test
    void savingAConfirmedSuggestionRemembersItWithoutChangingWhatTheUserChose() throws Exception {
        long groceries = standard("GROCERIES");
        long other = standard("OTHER");
        saved(card("2026-12-01", "Lidl", "-1.00"), card("2026-12-02", "Lidl", "-2.00"));
        chosen(category(other) + ",\"onlyThese\":true", lines().get(0));

        savedWith(confirmed(0, groceries), card("2026-12-03", "Lidl", "-3.00"), card("2026-12-04", "Lidl", "-4.00"));

        assertEquals(List.of(groceries, groceries, other, groceries), categories());
        assertEquals(groceries, remembered().get(0).path("categoryId").asLong());
        JsonNode next = previewed(card("2026-12-20", "Lidl", "-5.00"));
        assertEquals(groceries, next.path("categoryId").asLong());
        assertTrue(next.path("suggestedCategoryId").isNull());
    }

    @Test
    void whatWasRememberedSinceThePreviewGoesBeforeASuggestion() throws Exception {
        long groceries = standard("GROCERIES");
        long other = standard("OTHER");
        saved(card("2026-12-01", "Lidl", "-1.00"), card("2026-12-01", "Aldi", "-1.00"));
        for (JsonNode line : lines()) {
            chosen(line.path("shop").asText().equals("Lidl") ? category(other) : "\"decideEachTime\":true", line);
        }

        savedWith(confirmed(0, groceries), card("2026-12-02", "Lidl", "-2.00"));
        savedWith(confirmed(0, groceries), card("2026-12-03", "Aldi", "-3.00"));

        assertEquals(Arrays.asList(null, other), categories().subList(0, 2));
        assertEquals(List.of("true", "false"), remembered().findValuesAsText("decideEachTime"));
    }

    @Test
    void aRowSavedBeforeConfirmsNothing() throws Exception {
        String row = card("2026-12-01", "Lidl", "-1.00");
        saved(row);

        savedWith(confirmed(0, standard("GROCERIES")), row);

        assertEquals(Arrays.asList((Long) null), categories());
        assertEquals(0, remembered().size());
    }

    @Test
    void savingRefusesWhatIsNotTheSuggestionForTheShop() throws Exception {
        long groceries = standard("GROCERIES");
        String lidl = card("2026-12-01", "Lidl", "-1.00");
        String notForAll = "[{\"row\":0,\"categoryId\":%d,\"suggested\":true}]".formatted(groceries);

        assertEquals("A suggestion does not fit the shop. Choose the file again", error(saving(confirmed(0, standard("OTHER")), lidl)));
        assertEquals(400, saving(confirmed(0, 999_999), lidl).statusCode());
        assertEquals(400, saving(notForAll, lidl).statusCode());
        assertEquals(400, saving(confirmed(0, groceries), card("2026-12-01", "Bean Cafe", "-1.00")).statusCode());
        assertEquals(400, saving(confirmed(0, groceries), transfer("2026-12-01", "To Lidl", "-1.00")).statusCode());
        assertEquals(0, get("/api/transactions", token).path("transactions").size());
        assertEquals(0, remembered().size());
    }

    private HttpResponse<String> saving(String categories, String row) throws Exception {
        return upload("/api/statements?confirmed=true", HEADER + row, NEW_CURRENT, categories, token);
    }

    @Test
    void aRowChosenApartFromItsShopKeepsItsCategoryWhenTheSuggestionIsConfirmed() throws Exception {
        long groceries = standard("GROCERIES");
        long other = standard("OTHER");

        savedWith("[{\"row\":0,\"categoryId\":%d,\"all\":false},{\"row\":1,\"categoryId\":%d,\"all\":true,\"suggested\":true}]".formatted(other, groceries),
                card("2026-12-01", "Lidl", "-1.00"), card("2026-12-02", "Lidl", "-2.00"), card("2026-12-03", "Lidl", "-3.00"));

        assertEquals(List.of(groceries, groceries, other), categories());
    }

    @Test
    void theCashFlowSaysHowMuchHasNoCategory() throws Exception {
        saved(card("2026-12-01", "Bean Cafe", "-900.00"), transfer("2026-12-02", "Transfer from Invented Person", "300.00"));
        saveConfirmed(HEADER + "Transfer,Current,2026-12-03 09:00:00,2026-12-03 09:00:05,To Invented Person,-5000.00,25.00,HUF,COMPLETED,4075.00\n",
                into(onlyAccount(token)), token);

        JsonNode flow = get("/api/cashflow", token);

        assertEquals(300, flow.path("uncategorisedIn").asInt());
        // with its fee
        assertEquals(5925, flow.path("uncategorisedOut").asInt());
        assertEquals(0, flow.path("moneyIn").asInt());
        assertEquals(0, flow.path("moneyOut").asInt());
        assertEquals(0, flow.path("fees").asInt());
    }
}
