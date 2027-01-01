package com.portfolio;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.system.CapturedOutput;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Money paid back for a payment that was split. All statements here are invented. */
class SplitBillApiTest extends StatementApiSupport {

    private static final String DECEMBER = "/api/cashflow?from=2026-12-01&to=2026-12-31";
    private static final String GROCERY = "Card Payment,Current,2026-12-03 18:00:00,2026-12-05 03:00:00,Corner Grocery,-12000.00,0.00,HUF,COMPLETED,0.00\n";
    private static final String HALF = received("2026-12-09", "6000.00");

    private static String row(String type, String day, String description, String amount) {
        return "%s,Current,%s 12:00:00,%s 12:00:00,%s,%s,0.00,HUF,COMPLETED,0.00%n".formatted(type, day, day, description, amount);
    }

    private static String received(String day, String amount) {
        return row("Transfer", day, "Transfer from Invented Friend", amount);
    }

    private static String account(String name, boolean joint) {
        return "[{\"currency\":\"HUF\",\"newName\":\"%s\",\"joint\":%b}]".formatted(name, joint);
    }

    private String with(String... rows) throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + String.join("", rows), NEW_CURRENT, token);
        return token;
    }

    private long standard(String key, String token) throws Exception {
        return StreamSupport.stream(get("/api/categories", token).spliterator(), false)
                .filter(category -> category.path("standard").asText().equals(key)).findFirst().orElseThrow().path("id").asLong();
    }

    private JsonNode amount(String amount, String token) throws Exception {
        return StreamSupport.stream(get("/api/transactions", token).path("transactions").spliterator(), false)
                .filter(one -> one.path("amount").asDouble() == Double.parseDouble(amount)).findFirst().orElseThrow();
    }

    private long id(String amount, String token) throws Exception {
        return amount(amount, token).path("id").asLong();
    }

    private void categorise(String amount, String category, String token) throws Exception {
        HttpResponse<String> response = put("/api/transactions/" + id(amount, token) + "/category",
                "{\"categoryId\":%d,\"all\":false}".formatted(standard(category, token)), token);
        assertEquals(200, response.statusCode(), response.body());
    }

    private HttpResponse<String> link(long money, long payment, String token) throws Exception {
        return put("/api/transactions/" + money + "/paid-back-for", "{\"paymentId\":%d}".formatted(payment), token);
    }

    private void link(String money, String payment, String token) throws Exception {
        HttpResponse<String> response = link(id(money, token), id(payment, token), token);
        assertEquals(204, response.statusCode(), response.body());
    }

    private HttpResponse<String> undo(String money, String token) throws Exception {
        return send(to("/api/transactions/" + id(money, token) + "/paid-back-for").DELETE(), token);
    }

    private static String figures(JsonNode flow) {
        return "in %s out %s without %s".formatted(flow.path("moneyIn").asDouble(), flow.path("moneyOut").asDouble(), flow.path("withoutCategory"));
    }

    @Test
    void moneyPaidBackReducesTheCategoryOfItsPaymentAndFollowsIt() throws Exception {
        String token = with(GROCERY, HALF);
        categorise("-12000", "GROCERIES", token);
        JsonNode worth = get(DECEMBER, token).path("netWorth");

        link("6000", "-12000", token);

        assertEquals("in 0.0 out 6000.0 without 0", figures(get(DECEMBER, token)));
        assertEquals(worth, get(DECEMBER, token).path("netWorth"));
        JsonNode money = amount("6000", token);
        assertEquals("Corner Grocery 2026-12-05 -12000.0", money.at("/paidBackFor/shop").asText() + " " + money.at("/paidBackFor/day").asText()
                + " " + money.at("/paidBackFor/amount").asDouble());
        assertEquals(standard("GROCERIES", token), money.path("categoryId").asLong());
        assertEquals(6000, amount("-12000", token).path("paidBack").asDouble());
        assertTrue(amount("-12000", token).path("paidBackFor").isNull());

        categorise("-12000", "SHOPPING", token);

        assertEquals(List.of(standard("SHOPPING", token)), get(DECEMBER, token).path("spending").findValues("id").stream().map(JsonNode::asLong).toList());
        assertEquals(2, get("/api/transactions?category=" + standard("SHOPPING", token), token).path("found").asInt());

        assertEquals(204, undo("6000", token).statusCode());
        assertTrue(amount("6000", token).path("categoryId").isNull());
        assertTrue(amount("-12000", token).path("paidBack").isNull());
        assertEquals("in 0.0 out 12000.0 without 1", figures(get(DECEMBER, token)));
    }

    private String refused(String money, String payment, String token) throws Exception {
        return error(link(id(money, token), id(payment, token), token));
    }

    @Test
    void onlyMoneyReceivedIsLinkedAndOnlyToAnEarlierPayment() throws Exception {
        String token = with(row("Card Payment", "2026-12-10", "Night Market", "-7000.00"), GROCERY, HALF, TO_HOLIDAY, SAVED_UP,
                row("Exchange", "2026-12-02", "Exchanged to EUR", "-9000.00"));
        String notReceived = "Only money received by transfer can be paid back for a payment";
        String noPayment = "Money can only be paid back for a card payment or a transfer you sent";

        assertEquals(notReceived, refused("-7000", "-12000", token));
        assertEquals(noPayment, refused("6000", "6000", token));
        assertEquals(noPayment, refused("6000", "-9000", token));
        assertEquals(noPayment, refused("6000", "-2000", token));
        assertEquals("The payment was made after the money was received", refused("6000", "-7000", token));
        assertEquals("Choose a payment", error(put("/api/transactions/" + id("6000", token) + "/paid-back-for", "{}", token)));
    }

    @Test
    void noMoreCanBePaidBackThanThePaymentCost() throws Exception {
        String token = with(GROCERY, HALF, row("Transfer", "2026-12-10", "Transfer from Another Person", "6001.00"), row("Transfer", "2026-12-11", "Transfer from Another Person", "6000.00"));
        link("6000", "-12000", token);

        assertEquals("More would be paid back than the payment cost", refused("6001", "-12000", token));
        long other = StreamSupport.stream(get("/api/transactions?largest=6000", token).path("transactions").spliterator(), false)
                .filter(one -> one.path("paidBackFor").isNull()).findFirst().orElseThrow().path("id").asLong();
        assertEquals(204, link(other, id("-12000", token), token).statusCode());
        assertEquals("in 0.0 out 0.0 without 2", figures(get(DECEMBER, token)));
        assertEquals(409, link(other, id("-12000", token), token).statusCode());
    }

    @Test
    void theTransactionsOfSomeoneElseAreNotFound() throws Exception {
        String token = with(GROCERY, HALF);
        String someone = with(GROCERY, HALF);

        assertEquals(404, link(id("6000", token), id("-12000", token), someone).statusCode());
        assertEquals(404, link(id("6000", someone), id("-12000", token), someone).statusCode());
        assertEquals(404, send(to("/api/transactions/" + id("6000", token) + "/paid-back-for").DELETE(), someone).statusCode());
        assertEquals(404, send(to("/api/transactions/" + id("6000", token) + "/payments").GET(), someone).statusCode());
        assertEquals(401, link(id("6000", token), id("-12000", token), null).statusCode());
        // it is linked to nothing
        assertEquals(404, undo("6000", token).statusCode());
    }

    private long account(String name, String token) throws Exception {
        return StreamSupport.stream(get("/api/bank-accounts", token).spliterator(), false)
                .filter(one -> one.path("name").asText().equals(name)).findFirst().orElseThrow().path("id").asLong();
    }

    @Test
    void thePaymentCanBeOnAnotherPersonalAccountButNotInAnotherCurrencyOrOnAJointAccount() throws Exception {
        String token = with(HALF);
        saveConfirmed(HEADER + GROCERY, account("Second", false), token);
        saveConfirmed(HEADER + GROCERY.replace("-12000", "-13000"), account("Ours", true), token);
        saveConfirmed((HEADER + GROCERY.replace("-12000", "-14000")).replace("HUF", "EUR"),
                "[{\"currency\":\"EUR\",\"newName\":\"Euros\",\"joint\":false}]", token);

        String elsewhere = "The payment has to be on one of your own accounts or on the same joint account, in the same currency";
        assertEquals(elsewhere, refused("6000", "-13000", token));
        assertEquals(elsewhere, refused("6000", "-14000", token));
        link("6000", "-12000", token);
        // the list of one account shows the payment on the other one
        assertEquals("Corner Grocery", get("/api/transactions?account=" + account("Everyday", token), token)
                .at("/transactions/0/paidBackFor/shop").asText());
    }

    @Test
    void onAJointAccountItIsNoContributionAndNobodyIsTold() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + GROCERY + HALF, account("Ours", true), token);
        categorise("-12000", "GROCERIES", token);
        JsonNode before = get(DECEMBER + "&joint=true", token);
        assertEquals(6000, before.at("/contributions/byOthers").asDouble());

        link("6000", "-12000", token);

        JsonNode flow = get(DECEMBER + "&joint=true", token);
        assertEquals("in 0.0 out 6000.0 without 0", figures(flow));
        assertEquals("0.0 0.0", flow.at("/contributions/byOthers").asDouble() + " " + flow.at("/contributions/byUser").asDouble());
        assertEquals(before.path("balance"), flow.path("balance"));
        assertTrue(amount("6000", token).path("partner").isNull());
        assertTrue(amount("6000", token).path("contribution").isNull());
        assertEquals(400, put("/api/transactions/" + id("6000", token) + "/contribution", "{\"byUser\":true}", token).statusCode());
    }

    @Test
    void onlyThePaymentNeedsACategory() throws Exception {
        String token = with(GROCERY, HALF);
        link("6000", "-12000", token);

        JsonNode flow = get(DECEMBER, token);
        assertEquals("1 0.0 6000.0", flow.path("withoutCategory") + " " + flow.path("uncategorisedIn").asDouble() + " " + flow.path("uncategorisedOut").asDouble());
        assertEquals(1, get("/api/transactions?withoutCategory=true", token).path("found").asInt());
        assertEquals(1, get("/api/uncategorised", token).path("lines").size());
        HttpResponse<String> refused = put("/api/transactions/" + id("6000", token) + "/category",
                "{\"categoryId\":%d,\"all\":false}".formatted(standard("GROCERIES", token)), token);
        assertEquals("This was paid back for a payment and has its category. Undo that before choosing another one", error(refused));
    }

    @Test
    void whatIsRememberedForThePartnerWaitsUnderneathTheLink() throws Exception {
        String token = with(GROCERY, HALF, received("2026-12-20", "50.00"));
        categorise("-12000", "GROCERIES", token);
        link("6000", "-12000", token);

        HttpResponse<String> all = put("/api/transactions/" + id("50", token) + "/category",
                "{\"categoryId\":%d,\"all\":true}".formatted(standard("OTHER_INCOME", token)), token);

        // the list shows only these with the new category
        assertEquals("[" + id("50", token) + "]", json.readTree(all.body()).path("changed").toString());
        assertEquals("in 50.0 out 6000.0 without 0", figures(get(DECEMBER, token)));
        undo("6000", token);
        assertEquals("in 6050.0 out 12000.0 without 0", figures(get(DECEMBER, token)));
    }

    @Test
    void aBillIsExcludedAsAWhole() throws Exception {
        String token = with(GROCERY, HALF, received("2026-12-10", "3000.00"));
        categorise("-12000", "GROCERIES", token);
        assertEquals(200, put("/api/transactions/" + id("-12000", token) + "/excluded", "{\"excluded\":true}", token).statusCode());

        link("6000", "-12000", token);
        link("3000", "-12000", token);

        assertEquals("3 3", get(DECEMBER, token).path("excluded") + " " + get("/api/transactions?excluded=true", token).path("found"));
        for (String one : List.of("6000", "-12000")) {
            assertEquals(200, put("/api/transactions/" + id(one, token) + "/excluded", "{\"excluded\":false}", token).statusCode());
            assertEquals("0 in 0.0 out 3000.0 without 0", get(DECEMBER, token).path("excluded") + " " + figures(get(DECEMBER, token)));
            put("/api/transactions/" + id("3000", token) + "/excluded", "{\"excluded\":true}", token);
            assertEquals("3 in 0.0 out 0.0 without 0", get(DECEMBER, token).path("excluded") + " " + figures(get(DECEMBER, token)));
        }
    }

    @Test
    void aLaterMonthIsReducedByWhatWasPaidBackInIt() throws Exception {
        String token = with(GROCERY, received("2027-01-02", "6000.00"));
        categorise("-12000", "GROCERIES", token);
        link("6000", "-12000", token);

        assertEquals("in 0.0 out 12000.0 without 0", figures(get(DECEMBER, token)));
        assertEquals("in 0.0 out -6000.0 without 0", figures(get("/api/cashflow?from=2027-01-01&to=2027-01-31", token)));
        JsonNode groceries = get("/api/cashflow/categories/" + standard("GROCERIES", token) + "?from=2027-01-01&to=2027-01-31", token);
        assertEquals("-6000.0 Corner Grocery", groceries.at("/category/amount").asDouble() + " " + groceries.at("/payments/0/transaction/paidBackFor/shop").asText());
    }

    /** Also in the schema that is made from the entities. */
    @Test
    void uploadingAgainKeepsTheLinkAndUndoingTheImportOfThePaymentRemovesIt() throws Exception {
        String token = with(HALF);
        saveConfirmed(HEADER + GROCERY, into(onlyAccount(token)), token);
        link("6000", "-12000", token);

        assertEquals(1, saveConfirmed(HEADER + GROCERY + HALF + COFFEE, into(onlyAccount(token)), token));
        assertEquals("Corner Grocery", amount("6000", token).at("/paidBackFor/shop").asText());

        for (JsonNode one : get("/api/statements", token)) {
            if (one.path("lastDay").asText().equals("2026-12-05")) {
                assertEquals(204, send(to("/api/statements/" + one.path("id").asLong()).DELETE(), token).statusCode());
            }
        }
        assertEquals("true 2", amount("6000", token).path("paidBackFor").isNull() + " " + get("/api/transactions", token).path("found"));
    }

    @Test
    void anAccountWithABillCanBeDeleted() throws Exception {
        String token = with(GROCERY, HALF);
        link("6000", "-12000", token);

        assertEquals(204, send(to("/api/bank-accounts/" + onlyAccount(token)).DELETE(), token).statusCode());

        assertEquals(0, get("/api/transactions", token).path("found").asInt());
    }

    @Test
    void aBillIsNoTransferBetweenTheAccountsOfTheUser() throws Exception {
        String sent = row("Transfer", "2026-12-04", "To Invented Friend", "-5000.00");
        String token = with(sent, HALF);
        saveConfirmed(HEADER + row("Transfer", "2026-12-04", "From Invented Pair", "5000.00"), account("Second", false), token);
        assertEquals("OWN_TRANSFER", amount("5000", token).at("/pair/type").asText());
        String paired = "Undo the transfer between your accounts first";
        assertEquals(paired, refused("5000", "-5000", token));
        assertEquals(paired, refused("6000", "-5000", token));

        token = with(sent, received("2026-12-09", "2000.00"));
        link("2000", "-5000", token);
        saveConfirmed(HEADER + row("Transfer", "2026-12-04", "From Invented Pair", "5000.00")
                + row("Transfer", "2026-12-09", "To Invented Pair", "-2000.00"), account("Second", false), token);

        assertEquals("Everyday", get("/api/transactions?account=" + account("Everyday", token), token).at("/transactions/0/accountName").asText());
        assertTrue(amount("5000", token).path("pair").isNull());
        assertTrue(amount("-2000", token).path("pair").isNull());
        assertEquals(2000, amount("-5000", token).path("paidBack").asDouble());
    }

    @Test
    void theNamesOfABillAreFoundByASearch() throws Exception {
        String token = with(GROCERY, HALF);
        link("6000", "-12000", token);

        HttpResponse<String> found = send(to("/api/transactions/search").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"text\":\"corner\"}")), token);

        assertEquals(2, json.readTree(found.body()).path("found").asInt());
    }

    private List<String> suggested(String money, String token) throws Exception {
        JsonNode page = get("/api/transactions", token);
        return shops(page.path("suggestedPayments").path(String.valueOf(id(money, token))));
    }

    private static List<String> shops(JsonNode payments) {
        return StreamSupport.stream(payments.spliterator(), false)
                .map(one -> one.path("shop").isNull() ? one.path("partner").asText() : one.path("shop").asText()).toList();
    }

    @Test
    void anEqualShareIsSuggestedUntilTheUserSaysWhatItIs(CapturedOutput output) throws Exception {
        String token = with(GROCERY, row("Card Payment", "2026-12-08", "Night Market", "-18000.00"), HALF, COFFEE);

        assertEquals(List.of("Night Market", "Corner Grocery"), suggested("6000", token));
        get("/api/transactions/" + id("6000", token) + "/payments", token);
        assertTrue(output.getAll().contains("PaymentsToChooseDto"));
        assertFalse(output.getAll().contains("Corner Grocery"));
        // nothing is linked by itself
        assertTrue(amount("6000", token).path("paidBackFor").isNull());

        link("6000", "-12000", token);
        assertEquals(List.of(), suggested("6000", token));
        undo("6000", token);
        assertEquals(2, suggested("6000", token).size());
        categorise("6000", "OTHER_INCOME", token);
        assertEquals(List.of(), suggested("6000", token));
    }

    @Test
    void itIsSuggestedOnAJointAccountToo() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + GROCERY + HALF, account("Ours", true), token);

        assertEquals(List.of("Corner Grocery"), suggested("6000", token));

        put("/api/transactions/" + id("6000", token) + "/contribution", "{\"byUser\":true}", token);
        assertEquals(List.of(), suggested("6000", token));
    }

    @Test
    void thePaymentsToChooseFromAreTheEqualSharesAndThenTheNewest() throws Exception {
        String token = with(GROCERY, HALF,
                row("Card Payment", "2026-12-08", "Night Market", "-7000.00"),
                row("Card Payment", "2026-12-08", "Too Cheap", "-5999.00"),
                row("Card Payment", "2026-12-10", "Too Late", "-7000.00"),
                row("Card Payment", "2026-10-10", "Long Ago", "-7000.00"),
                row("Card Payment", "2026-10-09", "Too Long Ago", "-7000.00"),
                row("Transfer", "2026-12-07", "To Invented Person", "-7000.00"));

        JsonNode payments = get("/api/transactions/" + id("6000", token) + "/payments", token);

        assertEquals(List.of("Corner Grocery"), shops(payments.path("likely")));
        assertEquals(List.of("Night Market", "I*** P***", "Long Ago"), shops(payments.path("others")));
        assertEquals(60, payments.path("days").asInt());
        assertEquals("2026-12-05 -12000.0 CARD", payments.at("/likely/0/day").asText() + " " + payments.at("/likely/0/amount").asDouble()
                + " " + payments.at("/likely/0/kind").asText());
        assertEquals(400, send(to("/api/transactions/" + id("-12000", token) + "/payments").GET(), token).statusCode());
    }

    private void invest(String amount, String token) throws Exception {
        HttpResponse<String> response = put("/api/transactions/" + id(amount, token) + "/category",
                "{\"categoryId\":%d,\"all\":false,\"investedIn\":\"MANUAL\"}".formatted(standard("INVESTING", token)), token);
        assertEquals(200, response.statusCode(), response.body());
    }

    /** What went to an investment account or came back from it is there, whoever paid a part of it back. */
    @Test
    void theNetWorthAndItsGainDoNotChangeWithALinkToAnInvestment() throws Exception {
        for (String investment : List.of("-12000", "6000")) {
            String token = with(GROCERY, HALF);
            categorise("-12000", "GROCERIES", token);
            invest(investment, token);
            JsonNode before = get(DECEMBER, token).path("netWorth");

            link("6000", "-12000", token);

            assertEquals(before, get(DECEMBER, token).path("netWorth"), investment);
        }
    }

    /** Money sent to an own account outside the app makes the contribution less, and so what comes back of it makes it more. */
    @Test
    void onAJointAccountItCountsAsThePaymentDoesAlsoIfThatIsAContribution() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + row("Transfer", "2026-12-04", "To Invented Person", "-12000.00") + HALF, account("Ours", true), token);
        categorise("-12000", "OWN_TRANSFER", token);

        link("6000", "-12000", token);

        JsonNode flow = get(DECEMBER + "&joint=true", token);
        assertEquals("-6000.0 0.0", flow.at("/contributions/byUser").asDouble() + " " + flow.at("/contributions/byOthers").asDouble());
        assertEquals("in -6000.0 out 0.0 without 0", figures(flow));
    }

    @Test
    void aMoveFromAPocketThatIsRecognisedLaterIsNoLongerLinked() throws Exception {
        String token = with(GROCERY, BACK);
        link("500", "-12000", token);

        saveConfirmed(HEADER + TAKEN_OUT, into(onlyAccount(token)), token);

        assertEquals("FROM_POCKET", amount("500", token).path("move").asText());
        assertTrue(amount("-12000", token).path("paidBack").isNull());
    }

    private void exclude(String amount, boolean excluded, String token) throws Exception {
        assertEquals(200, put("/api/transactions/" + id(amount, token) + "/excluded", "{\"excluded\":%b}".formatted(excluded), token).statusCode());
    }

    private void undoImportUntil(String lastDay, String token) throws Exception {
        for (JsonNode one : get("/api/statements", token)) {
            if (one.path("lastDay").asText().equals(lastDay)) {
                assertEquals(204, send(to("/api/statements/" + one.path("id").asLong()).DELETE(), token).statusCode());
            }
        }
    }

    /** As the link of the Cash flow screen asks for them. */
    private String excludedCountedAndListed(String token) throws Exception {
        return get(DECEMBER, token).path("excluded") + " " + get("/api/transactions?excluded=true", token).path("found");
    }

    @Test
    void whetherTheMoneyItselfIsExcludedComesBackWhenTheLinkEnds() throws Exception {
        String token = with(HALF);
        saveConfirmed(HEADER + GROCERY, into(onlyAccount(token)), token);
        exclude("-12000", true, token);
        link("6000", "-12000", token);
        assertEquals("2 2", excludedCountedAndListed(token));

        undo("6000", token);
        assertFalse(amount("6000", token).path("excluded").asBoolean());
        assertEquals("1 1", excludedCountedAndListed(token));

        link("6000", "-12000", token);
        undoImportUntil("2026-12-05", token);
        assertFalse(amount("6000", token).path("excluded").asBoolean());

        // and the other way round
        exclude("6000", true, token);
        saveConfirmed(HEADER + GROCERY, into(onlyAccount(token)), token);
        link("6000", "-12000", token);
        assertEquals("0 0", excludedCountedAndListed(token));
        undo("6000", token);
        assertTrue(amount("6000", token).path("excluded").asBoolean());
        assertEquals("1 1", excludedCountedAndListed(token));
    }

    private static final String OTHER_SIDE = row("Transfer", "2026-12-09", "To Invented Pair", "-6000.00");

    @Test
    void moneyLinkedByMistakeIsPairedWithItsOtherSideAtOnce() throws Exception {
        String token = with(HALF);
        saveConfirmed(HEADER + GROCERY, into(onlyAccount(token)), token);
        link("6000", "-12000", token);
        saveConfirmed(HEADER + OTHER_SIDE, account("Second", false), token);
        assertTrue(amount("6000", token).path("pair").isNull());

        undo("6000", token);

        assertEquals("OWN_TRANSFER", amount("6000", token).at("/pair/type").asText());
    }

    @Test
    void moneyIsPairedWhenItsPaymentIsDeleted() throws Exception {
        String token = with(HALF);
        saveConfirmed(HEADER + GROCERY, into(onlyAccount(token)), token);
        link("6000", "-12000", token);
        saveConfirmed(HEADER + OTHER_SIDE, account("Second", false), token);

        undoImportUntil("2026-12-05", token);

        assertEquals("OWN_TRANSFER", amount("6000", token).at("/pair/type").asText());
    }

    /** Whether money came from outside is not decided by a link. */
    @Test
    void theNetWorthTakesMoneyFromOutsideAsSuchAlsoWhenItIsLinked() throws Exception {
        for (String transfer : List.of("6000", "-12000")) {
            String token = with(row("Transfer", "2026-12-04", "To Invented Person", "-12000.00"), HALF);
            categorise("-12000", "GROCERIES", token);
            categorise(transfer, "OWN_TRANSFER", token);
            JsonNode before = get(DECEMBER, token).path("netWorth");

            link("6000", "-12000", token);

            assertEquals(before, get(DECEMBER, token).path("netWorth"), transfer);
        }
    }

    @Test
    void aPaymentThatTurnsOutToBeAMoveToAPocketHasNothingPaidBack() throws Exception {
        String token = with(TO_HOLIDAY, received("2026-12-09", "1000.00"));
        link("1000", "-2000", token);

        saveConfirmed(HEADER + SAVED_UP, into(onlyAccount(token)), token);

        assertTrue(amount("1000", token).path("paidBackFor").isNull());
        assertEquals("1 1000.0", get(DECEMBER, token).path("withoutCategory") + " " + get(DECEMBER, token).path("uncategorisedIn").asDouble());
    }

    @Test
    void aMonthWithMoneyForAPaymentWithoutACategoryLeadsToThatPayment() throws Exception {
        String token = with(GROCERY, received("2027-01-02", "4000.00"), received("2027-01-03", "3000.00"));
        link("4000", "-12000", token);
        link("3000", "-12000", token);

        for (String period : List.of("from=2026-12-01&to=2027-01-31", "from=2027-01-01&to=2027-01-31")) {
            JsonNode open = get("/api/uncategorised?" + period, token);
            assertEquals(1, get("/api/cashflow?" + period, token).path("withoutCategory").asInt(), period);
            assertEquals("1 " + id("-12000", token), open.path("lines").size() + " " + open.at("/lines/0/transactionId"), period);
        }
        assertEquals(-7000, get("/api/cashflow?from=2027-01-01&to=2027-01-31", token).path("uncategorisedOut").asDouble());
        assertEquals(0, get("/api/uncategorised?from=2027-02-01&to=2027-02-28", token).path("lines").size());
    }

    private void declineSplit(String money, String token) throws Exception {
        HttpResponse<String> response = put("/api/transactions/" + id(money, token) + "/split-declined", "", token);
        assertEquals(204, response.statusCode(), response.body());
    }

    @Test
    void moneyIsNoLongerSuggestedOnceTheUserSaysThatItIsNoSplitBill() throws Exception {
        String token = with(GROCERY, HALF);

        declineSplit("6000", token);

        assertEquals(List.of(), suggested("6000", token));
        saveConfirmed(HEADER + GROCERY + HALF + COFFEE, into(onlyAccount(token)), token);
        assertEquals(List.of(), suggested("6000", token));
        // linking by hand takes it back
        link("6000", "-12000", token);
        assertEquals(409, put("/api/transactions/" + id("6000", token) + "/split-declined", "", token).statusCode());
        undo("6000", token);
        assertEquals(List.of("Corner Grocery"), suggested("6000", token));

        assertEquals(400, put("/api/transactions/" + id("-12000", token) + "/split-declined", "", token).statusCode());
        assertEquals(404, put("/api/transactions/" + id("6000", token) + "/split-declined", "", signUp()).statusCode());
    }

    @Test
    void moneyWithTheCategoryRememberedForItsPartnerIsStillSuggested() throws Exception {
        String token = with(GROCERY, HALF, received("2026-12-20", "50.00"));
        HttpResponse<String> all = put("/api/transactions/" + id("50", token) + "/category",
                "{\"categoryId\":%d,\"all\":true}".formatted(standard("OTHER_INCOME", token)), token);
        assertEquals(200, all.statusCode());
        assertEquals(List.of("Corner Grocery"), suggested("6000", token));

        categorise("6000", "GROCERIES", token);
        assertEquals(List.of(), suggested("6000", token));
    }

    @Test
    void moneyOnAJointAccountIsPaidBackForAPaymentThereOnly() throws Exception {
        String token = with(GROCERY);
        saveConfirmed(HEADER + HALF, account("Ours", true), token);
        saveConfirmed(HEADER + GROCERY.replace("-12000", "-13000"), account("Theirs", true), token);

        for (String payment : List.of("-12000", "-13000")) {
            assertEquals("The payment has to be on one of your own accounts or on the same joint account, in the same currency", refused("6000", payment, token));
        }
        assertEquals("[] []", likely("6000", token) + " " + others("6000", token));
    }

    @Test
    void moneyTakenOutOfAPocketIsNotPaidBack() throws Exception {
        String token = with(GROCERY, TAKEN_OUT, BACK);

        assertEquals("Only money received by transfer can be paid back for a payment", refused("500", "-12000", token));
    }

    private List<String> likely(String money, String token) throws Exception {
        return shops(get("/api/transactions/" + id(money, token) + "/payments", token).path("likely"));
    }

    private List<String> others(String money, String token) throws Exception {
        return shops(get("/api/transactions/" + id(money, token) + "/payments", token).path("others"));
    }
}
