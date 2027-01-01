package com.portfolio;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.net.http.HttpRequest;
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
            chosen.append(chosen.isEmpty() ? "" : ",").append("{\"row\":%d,\"categoryId\":%d}".formatted(i, standard(categories[i], token)));
        }
        HttpResponse<String> response = upload("/api/statements?confirmed=true", HEADER + String.join("", rows), choices, "[" + chosen + "]", token);
        assertEquals(200, response.statusCode(), response.body());
    }

    private String withDecember() throws Exception {
        String token = signUp();
        saveWith(account("Everyday", false), token, List.of(SALARY, MARKET, BIG, UNKNOWN), "SALARY", "GROCERIES", "GROCERIES", null);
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
        String token = withDecember();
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
        String token = withDecember();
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
        String token = withDecember();
        exclude("2026-12-03", true, token);
        String more = row("Card Payment", "2026-12-05 08:00:00", "Corner Market", "-100.00", "0.00", "2641.00");

        assertEquals(1, saveConfirmed(HEADER + SALARY + MARKET + BIG + UNKNOWN + more, into(onlyAccount(token)), token));

        assertTrue(listedOn("2026-12-03", token).path("excluded").asBoolean());
        assertFalse(listedOn("2026-12-05", token).path("excluded").asBoolean());
    }

    @Test
    void thePaymentsOfACategoryStillHaveItButNotInTheFigure() throws Exception {
        String token = withDecember();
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
        String token = withDecember();
        JsonNode big = listedOn("2026-12-03", token);

        assertEquals(404, exclude(big, "{\"excluded\":true}", signUp()).statusCode());
        assertEquals(401, exclude(big, "{\"excluded\":true}", null).statusCode());
        assertEquals(400, exclude(big, "{}", token).statusCode());
        assertFalse(listedOn("2026-12-03", token).path("excluded").asBoolean());
    }

    private static final String POCKET_ROW = SAVED_UP.replace(",0.00,HUF", ",3.00,HUF");

    /** Neither the list nor the fee must depend on which statement was first. */
    private void aMoveThatArrivesInParts(String first, String second) throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + first, account("Everyday", false), token);
        exclude("2026-12-05", true, token);

        assertEquals(1, saveConfirmed(HEADER + second, into(onlyAccount(token)), token));

        JsonNode all = listed("", token);
        assertEquals("1 TO_POCKET true", all.size() + " " + all.at("/0/move").asText() + " " + all.at("/0/excluded"));
        assertEquals("in 0.0 out 0.0 saved 0.0 fees 0.0 excluded 1", figures(get(DECEMBER, token)));
        exclude("2026-12-05", false, token);
        assertEquals("in 0.0 out 3.0 saved -3.0 fees 3.0 excluded 0", figures(get(DECEMBER, token)));
    }

    @Test
    void aMoveStaysExcludedWhenItsRowOutsideThePocketsArrivesLater() throws Exception {
        aMoveThatArrivesInParts(POCKET_ROW, TO_HOLIDAY);
    }

    @Test
    void aMoveStaysExcludedWhenItsRowInThePocketsArrivesLater() throws Exception {
        aMoveThatArrivesInParts(TO_HOLIDAY, POCKET_ROW);
    }

    @Test
    void anotherUploadExcludesNoIdenticalMoveAndNoOtherPocket() throws Exception {
        String token = signUp();
        String fromTrips = "Transfer,Savings,2026-12-08 09:00:00,2026-12-08 09:00:00,Pocket Withdrawal,-40.00,0.00,HUF,COMPLETED,0.00\n";
        String toHoliday = "Transfer,Savings,2026-12-08 09:00:00,2026-12-08 09:00:00,To pocket HUF Holiday from HUF,40.00,0.00,HUF,COMPLETED,0.00\n";
        saveConfirmed(HEADER + TO_HOLIDAY + TO_HOLIDAY + POCKET_ROW + POCKET_ROW + fromTrips + toHoliday, account("Everyday", false), token);
        exclude("2026-12-05", true, token);
        exclude("2026-12-08", true, token);
        assertEquals("in 0.0 out 3.0 saved -3.0 fees 3.0 excluded 2", figures(get(DECEMBER, token)));

        saveConfirmed(HEADER + COFFEE, into(onlyAccount(token)), token);

        assertEquals(2, get(DECEMBER, token).path("excluded").asInt());
        assertEquals(3, get(DECEMBER, token).path("fees").asDouble());
    }

    @Test
    void onlyTheExcludedSideOfAPairIsLeftOut() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + row("Transfer", "2026-12-06 08:00:00", "To Invented Pair", "-4000.00", "0.00", "1000.00"), account("Everyday", false), token);
        saveConfirmed(HEADER + row("Transfer", "2026-12-06 08:00:00", "From Invented Pair", "4000.00", "0.00", "4000.00"), account("Ours", true), token);
        JsonNode before = get(DECEMBER, token);
        JsonNode joint = get(DECEMBER + "&joint=true", token);
        assertEquals("4000.0 4000.0", before.path("moneyOut").asDouble() + " " + joint.at("/contributions/byUser").asDouble());
        JsonNode sent = StreamSupport.stream(listed("", token).spliterator(), false)
                .filter(transaction -> transaction.path("amount").asDouble() < 0).findFirst().orElseThrow();

        HttpResponse<String> excluded = exclude(sent, "{\"excluded\":true}", token);

        assertEquals("JOINT_ACCOUNT", json.readTree(excluded.body()).at("/pair/type").asText());
        JsonNode flow = get(DECEMBER, token);
        assertEquals("in 0.0 out 0.0 saved 0.0 fees 0.0 excluded 1", figures(flow));
        assertEquals(before.path("netWorth"), flow.path("netWorth"));
        assertEquals(joint, get(DECEMBER + "&joint=true", token));
    }

    /** The net worth has it, so the place still matters. */
    @Test
    void anExcludedInvestmentStillNeedsItsPlace() throws Exception {
        String token = withDecember();
        long id = exclude("2026-12-04", true, token).path("id").asLong();
        // as after moving it there from a deleted category
        jdbc.update("update bank_transaction set category_id = ?, invested_in = null where id = ?", standard("INVESTING", token), id);

        JsonNode open = listed("withoutCategory=true", token);

        assertEquals(1, open.size());
        assertEquals(id, open.at("/0/id").asLong());
    }

    @Test
    void theNumberExcludedIsOfThePeriodWithItsFirstAndLastDay() throws Exception {
        String token = signUp();
        List<String> times = List.of("2026-11-30 23:59:59", "2026-12-01 00:00:00", "2026-12-31 23:59:59", "2027-01-01 00:00:00");
        saveWith(account("Everyday", false), token, times.stream().map(time -> row("Card Payment", time, "Corner Market", "-10.00", "0.00", "0.00")).toList());
        for (String time : times) {
            exclude(time.substring(0, 10), true, token);
        }

        assertEquals(2, get(DECEMBER, token).path("excluded").asInt());
    }

    /** As the links of the Cash flow screen ask for them. */
    private int found(JsonNode flow, String account, String token) throws Exception {
        return get("/api/transactions?excluded=true&from=%s&to=%s&account=%s".formatted(flow.path("from").asText(), flow.path("to").asText(), account), token)
                .path("found").asInt();
    }

    private String accountId(String name, String token) throws Exception {
        return StreamSupport.stream(get("/api/bank-accounts", token).spliterator(), false)
                .filter(account -> account.path("name").asText().equals(name)).findFirst().orElseThrow().path("id").asText();
    }

    @Test
    void theListHasAsManyExcludedOnesAsTheCashFlowCounts() throws Exception {
        String token = signUp();
        String earlier = row("Card Payment", "2026-11-30 23:59:59", "Corner Market", "-10.00", "0.00", "0.00");
        saveConfirmed(HEADER + earlier + MARKET + TO_HOLIDAY + POCKET_ROW, account("First", false), token);
        saveConfirmed(HEADER + earlier.replace("Corner Market", "Bean Cafe") + BIG, account("Second", false), token);
        assertEquals(0, found(get(DECEMBER, token), "", token));
        for (JsonNode transaction : listed("", token)) {
            assertEquals(200, exclude(transaction, "{\"excluded\":true}", token).statusCode());
        }

        // without a joint account one link is enough
        JsonNode flow = get(DECEMBER, token);
        assertEquals("3 3", flow.path("excluded") + " " + found(flow, "", token));

        saveConfirmed(HEADER + UNKNOWN, account("Ours", true), token);
        exclude("2026-12-04", true, token);
        flow = get(DECEMBER, token);
        assertEquals(3, flow.path("excluded").asInt());
        assertEquals(3, found(flow, accountId("First", token), token) + found(flow, accountId("Second", token), token));
        JsonNode joint = get(DECEMBER + "&joint=true", token);
        assertEquals("1 1", joint.path("excluded") + " " + found(joint, accountId("Ours", token), token));
    }

    @Test
    void theExcludedOnesCanBeFilteredSortedAndSearched() throws Exception {
        String token = withDecember();
        for (String day : List.of("2026-12-01", "2026-12-02", "2026-12-03")) {
            exclude(day, true, token);
        }

        assertEquals(List.of("2026-12-02", "2026-12-03"), listed("excluded=true&direction=OUT&sort=SMALLEST", token).findValuesAsText("day"));
        assertEquals(1, listed("excluded=true&category=" + standard("SALARY", token), token).size());
        HttpResponse<String> searched = send(to("/api/transactions/search?excluded=true&smallest=3000").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"text\":\"corner\"}")), token);
        assertEquals("1 2026-12-03", json.readTree(searched.body()).path("found") + " " + json.readTree(searched.body()).at("/transactions/0/day").asText());
    }
}
