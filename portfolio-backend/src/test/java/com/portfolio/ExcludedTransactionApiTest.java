package com.portfolio;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Transactions the user keeps out of the figures. All statements here are invented. */
class ExcludedTransactionApiTest extends StatementApiSupport {

    private static final String DECEMBER = "/api/cashflow?from=2026-12-01&to=2026-12-31";
    private static final String SALARY = row("Transfer", "2026-12-01 08:00:00", "Payment from Invented Firm", "10000.00", "0.00", "10000.00");
    private static final String MARKET = row("Card Payment", "2026-12-02 08:00:00", "Corner Market", "-2500.00", "0.00", "7500.00");
    private static final String BIG = row("Card Payment", "2026-12-03 08:00:00", "Corner Market", "-4000.00", "50.00", "3450.00");
    private static final String UNKNOWN = row("Card Payment", "2026-12-04 08:00:00", "Unknown Shop", "-700.00", "9.00", "2741.00");

    private static String row(String type, String time, String description, String amount, String fee, String balance) {
        return "%s,Current,%s,%s,%s,%s,%s,HUF,COMPLETED,%s%n".formatted(type, time, time, description, amount, fee, balance);
    }

    private static String account(String name, boolean joint) {
        return "[{\"currency\":\"HUF\",\"newName\":\"%s\",\"joint\":%b}]".formatted(name, joint);
    }

    private long standard(String key, String token) throws Exception {
        return StreamSupport.stream(get("/api/categories", token).spliterator(), false)
                .filter(category -> category.path("standard").asText().equals(key)).findFirst().orElseThrow().path("id").asLong();
    }

    /** @param categories the default category of each row, null for none */
    private void saveWith(String choices, String token, List<String> rows, String... categories) throws Exception {
        StringBuilder chosen = new StringBuilder();
        for (int i : IntStream.range(0, categories.length).filter(i -> categories[i] != null).toArray()) {
            chosen.append(chosen.isEmpty() ? "" : ",").append("{\"row\":%d,\"categoryId\":%d%s}".formatted(i, standard(categories[i], token),
                    categories[i].equals("INVESTING") ? ",\"investedIn\":\"IBKR\"" : ""));
        }
        HttpResponse<String> response = upload("/api/statements?confirmed=true", HEADER + String.join("", rows), choices, "[" + chosen + "]", token);
        assertEquals(200, response.statusCode(), response.body());
    }

    private String withDecember(boolean joint) throws Exception {
        String token = signUp();
        saveWith(account("Everyday", joint), token, List.of(SALARY, MARKET, BIG, UNKNOWN), "SALARY", "GROCERIES", "GROCERIES", null);
        return token;
    }

    private JsonNode listed(String filter, String token) throws Exception {
        return get("/api/transactions?" + filter, token).path("transactions");
    }

    private JsonNode listedOn(String day, String token) throws Exception {
        return StreamSupport.stream(listed("", token).spliterator(), false)
                .filter(transaction -> transaction.path("day").asText().equals(day)).findFirst().orElseThrow();
    }

    private HttpResponse<String> exclude(JsonNode transaction, String body, String token) throws Exception {
        return put("/api/transactions/" + transaction.path("id").asLong() + "/excluded", body, token);
    }

    private JsonNode exclude(String day, boolean excluded, String token) throws Exception {
        HttpResponse<String> response = exclude(listedOn(day, token), "{\"excluded\":%b}".formatted(excluded), token);
        assertEquals(200, response.statusCode(), response.body());
        return json.readTree(response.body());
    }

    private static String figures(JsonNode flow) {
        return "in %s out %s saved %s fees %s excluded %s".formatted(flow.path("moneyIn").asDouble(), flow.path("moneyOut").asDouble(),
                flow.path("saved").asDouble(), flow.path("fees").asDouble(), flow.path("excluded").asInt());
    }

    @Test
    void anExcludedTransactionIsInNoFigureUntilItIsIncludedAgain() throws Exception {
        String token = withDecember(false);
        JsonNode before = get(DECEMBER, token);
        assertEquals("in 10000.0 out 6550.0 saved 3450.0 fees 50.0 excluded 0", figures(before));

        JsonNode excluded = exclude("2026-12-03", true, token);

        assertTrue(excluded.path("excluded").asBoolean());
        assertEquals(standard("GROCERIES", token), excluded.path("categoryId").asLong());
        JsonNode flow = get(DECEMBER, token);
        assertEquals("in 10000.0 out 2500.0 saved 7500.0 fees 0.0 excluded 1", figures(flow));
        assertEquals(2500, flow.at("/spending/0/amount").asDouble());
        assertEquals(2500, flow.at("/months/0/moneyOut").asDouble());
        assertEquals(before.path("netWorth"), flow.path("netWorth"));
        // the other one of the shop is not
        assertEquals(List.of(false, true, false, false), StreamSupport.stream(listed("", token).spliterator(), false)
                .map(transaction -> transaction.path("excluded").asBoolean()).toList());

        assertFalse(exclude("2026-12-03", false, token).path("excluded").asBoolean());
        assertEquals(before, get(DECEMBER, token));
    }

    @Test
    void theExcludedOnesCanBeListedAndNeedNoCategory() throws Exception {
        String token = withDecember(false);
        assertEquals(1, listed("withoutCategory=true", token).size());
        assertEquals(1, get("/api/uncategorised", token).path("lines").size());

        exclude("2026-12-04", true, token);

        assertEquals(0, listed("withoutCategory=true", token).size());
        assertEquals("[] 0", get("/api/uncategorised", token).path("lines") + " " + get("/api/uncategorised", token).path("others"));
        assertEquals("0 0.0", get(DECEMBER, token).path("withoutCategory") + " " + get(DECEMBER, token).path("uncategorisedOut"));
        JsonNode excluded = listed("excluded=true", token);
        assertEquals("Unknown Shop", excluded.at("/0/shop").asText());
        assertEquals(1, excluded.size());
        assertEquals(4, listed("", token).size());
    }

    /** So that it need not be sorted out a second time. */
    @Test
    void aCategoryChosenForItsShopIsThereWhenItIsIncludedAgain() throws Exception {
        String token = signUp();
        saveWith(account("Everyday", false), token, List.of(UNKNOWN, UNKNOWN.replace("12-04", "12-05")));
        exclude("2026-12-04", true, token);
        long open = listedOn("2026-12-05", token).path("id").asLong();

        assertEquals(200, put("/api/uncategorised", "{\"transactionIds\":[%d],\"categoryId\":%d}".formatted(open, standard("SHOPPING", token)), token)
                .statusCode());

        assertEquals(standard("SHOPPING", token), exclude("2026-12-04", false, token).path("categoryId").asLong());
    }

    @Test
    void uploadingTheStatementAgainLeavesItExcluded() throws Exception {
        String token = withDecember(false);
        exclude("2026-12-03", true, token);
        String more = row("Card Payment", "2026-12-05 08:00:00", "Corner Market", "-100.00", "0.00", "2641.00");

        assertEquals(1, saveConfirmed(HEADER + SALARY + MARKET + BIG + UNKNOWN + more, into(onlyAccount(token)), token));

        assertTrue(listedOn("2026-12-03", token).path("excluded").asBoolean());
        assertFalse(listedOn("2026-12-05", token).path("excluded").asBoolean());
    }

    @Test
    void thePaymentsOfACategoryStillHaveItButNotInTheFigure() throws Exception {
        String token = withDecember(false);
        exclude("2026-12-03", true, token);

        JsonNode groceries = get("/api/cashflow/categories/" + standard("GROCERIES", token) + "?from=2026-12-01&to=2026-12-31", token);

        assertEquals(2500, groceries.at("/category/amount").asDouble());
        assertEquals(2500, groceries.at("/months/0/amount").asDouble());
        assertEquals("true -4000.0", groceries.at("/payments/0/transaction/excluded") + " " + groceries.at("/payments/0/converted"));
        assertEquals("false -2500.0", groceries.at("/payments/1/transaction/excluded") + " " + groceries.at("/payments/1/converted"));
    }

    @Test
    void itWorksForAJointAccountAndWhatWasPaidIn() throws Exception {
        String token = signUp();
        saveWith(account("Ours", true), token, List.of(
                row("Transfer", "2026-12-01 08:00:00", "Payment from Invented Other", "10000.00", "0.00", "10000.00"), MARKET, BIG), null, "GROCERIES", "GROCERIES");
        JsonNode before = get(DECEMBER + "&joint=true", token);
        assertEquals("in 10000.0 out 6550.0 saved 3450.0 fees 50.0 excluded 0", figures(before));

        exclude("2026-12-01", true, token);
        exclude("2026-12-03", true, token);

        JsonNode flow = get(DECEMBER + "&joint=true", token);
        assertEquals("in 0.0 out 2500.0 saved -2500.0 fees 0.0 excluded 2", figures(flow));
        assertEquals(0, flow.at("/contributions/byOthers").asDouble());
        assertEquals(before.path("balance"), flow.path("balance"));
    }

    @Test
    void theFeeOfAnOwnTransferOrAPocketMoveIsExcludedWithIt() throws Exception {
        String token = signUp();
        saveWith(account("Everyday", false), token, List.of(
                row("Exchange", "2026-12-04 08:00:00", "Exchanged to EUR", "-1000.00", "7.00", "0.00"), TO_HOLIDAY, SAVED_UP.replace(",0.00,HUF", ",3.00,HUF")));
        assertEquals("in 0.0 out 10.0 saved -10.0 fees 10.0 excluded 0", figures(get(DECEMBER, token)));

        assertEquals("TO_POCKET", exclude("2026-12-05", true, token).path("move").asText());
        assertEquals("in 0.0 out 7.0 saved -7.0 fees 7.0 excluded 1", figures(get(DECEMBER, token)));
        exclude("2026-12-04", true, token);
        assertEquals("in 0.0 out 0.0 saved 0.0 fees 0.0 excluded 2", figures(get(DECEMBER, token)));
        assertEquals(2, listed("excluded=true", token).size());

        exclude("2026-12-05", false, token);
        assertEquals("in 0.0 out 3.0 saved -3.0 fees 3.0 excluded 1", figures(get(DECEMBER, token)));
    }

    @Test
    void onlyTheUsersOwnTransactionsCanBeExcluded() throws Exception {
        String token = withDecember(false);
        JsonNode big = listedOn("2026-12-03", token);

        assertEquals(404, exclude(big, "{\"excluded\":true}", signUp()).statusCode());
        assertEquals(401, exclude(big, "{\"excluded\":true}", null).statusCode());
        assertEquals(400, exclude(big, "{}", token).statusCode());
        assertFalse(listedOn("2026-12-03", token).path("excluded").asBoolean());
    }
}
