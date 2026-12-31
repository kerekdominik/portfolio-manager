package com.portfolio;

import com.fasterxml.jackson.databind.JsonNode;
import com.portfolio.service.impl.OwnTransfersAtStart;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Money moved between the user's own accounts. All statements here are invented. */
class OwnTransferApiTest extends StatementApiSupport {

    private static final String TO_SECOND =
            "Transfer,Current,2026-12-05 08:00:00,2026-12-05 08:00:01,To Invented Person,-3000.00,0.00,HUF,COMPLETED,7000.00\n";
    private static final String FROM_FIRST =
            "Transfer,Current,2026-12-05 08:00:00,2026-12-05 08:00:01,Transfer from Invented Person,3000.00,0.00,HUF,COMPLETED,3000.00\n";
    private static final String TOPPED_UP =
            "Deposit,Current,2026-12-06 10:00:20,2026-12-06 10:00:21,Payment from Invented Person,2000.00,0.00,HUF,COMPLETED,2000.00\n";
    private static final String FORINTS =
            "Exchange,Current,2026-12-07 08:00:00,2026-12-07 08:00:00,Exchanged to EUR,-4000.00,0.00,HUF,COMPLETED,3000.00\n";
    private static final String EUROS =
            "Exchange,Current,2026-12-07 08:00:00,2026-12-07 08:00:00,Exchanged from HUF,10.00,0.00,EUR,COMPLETED,10.00\n";

    @Autowired
    private OwnTransfersAtStart atStart;

    private static OtpFile topUp() {
        return new OtpFile().row("1", "2026-12-06", OtpFile.CARD, "REVOLUT**1234*", "-2000.0");
    }

    private static String named(String name, String currency, boolean joint) {
        return "[{\"currency\":\"%s\",\"newName\":\"%s\",\"joint\":%b,\"balance\":0}]".formatted(currency, name, joint);
    }

    private void saveOtp(OtpFile file, String token) throws Exception {
        HttpResponse<String> response = upload("/api/statements", file.bytes(), named("Salary", "HUF", false), token);
        assertEquals(200, response.statusCode(), response.body());
    }

    private JsonNode transactions(String token) throws Exception {
        return get("/api/transactions", token).path("transactions");
    }

    private JsonNode of(String account, String token) throws Exception {
        return StreamSupport.stream(transactions(token).spliterator(), false)
                .filter(transaction -> transaction.path("accountName").asText().equals(account)).findFirst().orElseThrow();
    }

    private static String pair(JsonNode transaction) {
        JsonNode pair = transaction.path("pair");
        return pair.isNull() ? null : pair.path("type").asText() + " " + pair.path("accountName").asText();
    }

    private String standard(JsonNode transaction, String token) throws Exception {
        return StreamSupport.stream(get("/api/categories", token).spliterator(), false)
                .filter(category -> category.path("id").equals(transaction.path("categoryId")))
                .map(category -> category.path("standard").asText()).findFirst().orElse(null);
    }

    private long id(String standard, String token) throws Exception {
        return StreamSupport.stream(get("/api/categories", token).spliterator(), false)
                .filter(category -> category.path("standard").asText().equals(standard)).findFirst().orElseThrow().path("id").asLong();
    }

    private HttpResponse<String> undo(JsonNode transaction, String token) throws Exception {
        return send(to("/api/transactions/" + transaction.path("id").asLong() + "/pair").DELETE(), token);
    }

    private int withoutCategory(String token) throws Exception {
        return get("/api/transactions?withoutCategory=true", token).path("transactions").size();
    }

    @Test
    void aTransferBetweenOwnAccountsIsFoundInWhicheverOrderTheyAreUploaded() throws Exception {
        for (boolean firstOneFirst : List.of(true, false)) {
            String token = signUp();
            if (firstOneFirst) {
                saveConfirmed(HEADER + TO_SECOND, named("First", "HUF", false), token);
                assertEquals(1, withoutCategory(token));
            }
            saveConfirmed(HEADER + FROM_FIRST, named("Second", "HUF", false), token);
            if (!firstOneFirst) {
                saveConfirmed(HEADER + TO_SECOND, named("First", "HUF", false), token);
            }

            assertEquals("OWN_TRANSFER Second", pair(of("First", token)));
            assertEquals("OWN_TRANSFER First", pair(of("Second", token)));
            assertEquals(0, withoutCategory(token));
            assertNotEquals("OUTSIDE", of("First", token).path("missingSide").asText());
        }
    }

    @Test
    void anExchangeIsAnOwnTransferAlsoWithoutItsOtherSide() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + FORINTS, named("Forints", "HUF", false), token);
        JsonNode alone = of("Forints", token);
        assertEquals("OWN_TRANSFER", standard(alone, token));
        assertEquals("OUTSIDE", alone.path("missingSide").asText());

        saveConfirmed(HEADER + EUROS, named("Euros", "EUR", false), token);
        assertEquals("OWN_TRANSFER Euros", pair(of("Forints", token)));
        assertNotEquals("OUTSIDE", of("Forints", token).path("missingSide").asText());
    }

    @Test
    void aTopUpOfRevolutIsAnOwnTransferWithOrWithoutItsOtherSide() throws Exception {
        String token = signUp();
        saveOtp(topUp(), token);
        assertEquals("OWN_TRANSFER", standard(of("Salary", token), token));
        assertEquals("OUTSIDE", of("Salary", token).path("missingSide").asText());

        saveConfirmed(HEADER + TOPPED_UP, named("Everyday", "HUF", false), token);
        assertEquals("OWN_TRANSFER Everyday", pair(of("Salary", token)));
        assertEquals("OWN_TRANSFER Salary", pair(of("Everyday", token)));
    }

    @Test
    void moneyMovedToAJointAccountIsSpendingAndNotAnOwnTransfer() throws Exception {
        String token = signUp();
        saveOtp(topUp(), token);
        saveConfirmed(HEADER + TOPPED_UP, named("Ours", "HUF", true), token);

        assertEquals("JOINT_ACCOUNT Ours", pair(of("Salary", token)));
        assertEquals("CONTRIBUTION Salary", pair(of("Ours", token)));
        assertEquals("JOINT_ACCOUNT", standard(of("Salary", token), token));
        assertTrue(of("Ours", token).path("categoryId").isNull());
        assertNotEquals("OUTSIDE", of("Salary", token).path("missingSide").asText());
        assertEquals(0, withoutCategory(token));
    }

    @Test
    void anUndonePairDoesNotComeBack() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + TO_SECOND, named("First", "HUF", false), token);
        saveConfirmed(HEADER + FROM_FIRST, named("Second", "HUF", false), token);
        String correction = "{\"categoryId\":" + id("OTHER", token) + "}";
        String path = "/api/transactions/" + of("First", token).path("id").asLong() + "/category";
        assertEquals("This is a transfer between your accounts. Undo that before choosing a category", error(put(path, correction, token)));
        assertEquals(404, undo(of("First", token), signUp()).statusCode());

        assertEquals(204, undo(of("Second", token), token).statusCode());
        assertEquals(null, pair(of("First", token)));
        assertEquals(2, withoutCategory(token));
        assertEquals(200, put(path, correction, token).statusCode());
        assertEquals(404, undo(of("First", token), token).statusCode());

        saveConfirmed(HEADER + EUROS, named("Euros", "EUR", false), token);
        atStart.run(null);
        assertEquals(null, pair(of("First", token)));
        assertEquals("OTHER", standard(of("First", token), token));
    }

    @Test
    void thePreviewShowsAPairAndLetsTheUserUndoIt() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + TO_SECOND, named("First", "HUF", false), token);
        long first = of("First", token).path("id").asLong();
        String file = HEADER + FROM_FIRST;

        JsonNode row = part(preview(file, named("Ours", "HUF", true), token), 0).path("rows").get(0);
        assertEquals("CONTRIBUTION First", pair(row));
        row = part(preview(file, null, token), 0).path("rows").get(0);
        assertEquals("OWN_TRANSFER First", pair(row));
        assertEquals("2026-12-05", row.path("pair").path("day").asText());
        assertEquals(first, row.path("pair").path("transactionId").asLong());
        assertFalse(row.path("categorisable").asBoolean());

        String undone = "[{\"row\":0,\"transactionId\":%d}]".formatted(first);
        HttpResponse<String> again = upload("/api/statements/preview", file.getBytes(), null, null, undone, token);
        row = part(json.readTree(again.body()).path("sections"), 0).path("rows").get(0);
        assertEquals(null, pair(row));
        assertTrue(row.path("categorisable").asBoolean());

        String second = named("Second", "HUF", false);
        String other = "[{\"row\":%d,\"transactionId\":%d}]";
        assertEquals(400, upload("/api/statements", file.getBytes(), second, null, other.formatted(5, first), token).statusCode());
        assertEquals(404, upload("/api/statements", file.getBytes(), second, null, other.formatted(0, 999_999), token).statusCode());
        assertEquals(200, upload("/api/statements", file.getBytes(), second, null, undone, token).statusCode());
        assertEquals(null, pair(of("Second", token)));
        atStart.run(null);
        assertEquals(null, pair(of("Second", token)));
    }

    @Test
    void bothSidesCanBeInOneFile() throws Exception {
        String token = signUp();
        String file = HEADER + FORINTS + EUROS;
        JsonNode sections = preview(file, null, token);
        assertEquals("OWN_TRANSFER EUR", pair(sections.get(0).path("parts").get(0).path("rows").get(0)));
        assertEquals(0, sections.get(1).path("parts").get(0).path("rows").get(0).path("pair").path("row").asInt());

        String both = named("Forints", "HUF", false).replace("]", ",") + named("Euros", "EUR", false).substring(1);
        assertEquals(200, upload("/api/statements", file.getBytes(), both, null, "[{\"row\":1,\"otherRow\":0}]", token).statusCode());
        assertEquals(null, pair(of("Forints", token)));
        assertEquals("OWN_TRANSFER", standard(of("Forints", token), token));
    }

    @Test
    void undoingAnImportUndoesItsPairs() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + TO_SECOND, named("First", "HUF", false), token);
        saveConfirmed(HEADER + FROM_FIRST, named("Second", "HUF", false), token);
        long newest = get("/api/statements", token).get(0).path("id").asLong();

        assertEquals(204, send(to("/api/statements/" + newest).DELETE(), token).statusCode());

        assertEquals(1, transactions(token).size());
        assertEquals(null, pair(of("First", token)));
        assertEquals(1, withoutCategory(token));
    }

    @Test
    void transactionsSavedByAnEarlierVersionArePairedAtStart() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + TO_SECOND + FORINTS, named("First", "HUF", false), token);
        saveConfirmed(HEADER + FROM_FIRST, named("Second", "HUF", false), token);
        jdbc.update("delete from transfer_pair");
        jdbc.update("update bank_transaction set category_id = null");

        atStart.run(null);

        assertEquals("OWN_TRANSFER First", pair(of("Second", token)));
        assertEquals(0, withoutCategory(token));
    }

    @Test
    void theUserSaysWhereAnInvestmentWentAndItIsRemembered() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + RENT, named("Everyday", "HUF", false), token);
        long investing = id("INVESTING", token);
        String path = "/api/transactions/" + of("Everyday", token).path("id").asLong() + "/category";
        assertEquals("Say whether it went to IBKR or to Manual", error(put(path, "{\"categoryId\":" + investing + "}", token)));

        assertEquals(200, put(path, "{\"categoryId\":%d,\"all\":true,\"investedIn\":\"IBKR\"}".formatted(investing), token).statusCode());
        assertEquals("IBKR", of("Everyday", token).path("investedIn").asText());

        String later = HEADER + RENT.replace("2026-12-03", "2026-12-13");
        String into = into(onlyAccount(token));
        JsonNode row = part(preview(later, into, token), 0).path("rows").get(0);
        assertEquals("IBKR", row.path("investedIn").asText());
        assertEquals(400, upload("/api/statements?confirmed=true", later, into, "[{\"row\":0,\"categoryId\":%d}]".formatted(investing), token).statusCode());
        HttpResponse<String> saved = upload("/api/statements?confirmed=true", later, into,
                "[{\"row\":0,\"categoryId\":%d,\"investedIn\":\"MANUAL\"}]".formatted(investing), token);
        assertEquals(200, saved.statusCode(), saved.body());
        assertEquals(List.of("MANUAL", "IBKR"), transactions(token).findValuesAsText("investedIn"));

        assertEquals(200, put(path, "{\"categoryId\":%d,\"investedIn\":\"IBKR\"}".formatted(id("OTHER", token)), token).statusCode());
        assertTrue(transactions(token).get(1).path("investedIn").isNull());
    }

    @Test
    void aBetterPairThatArrivesLaterReplacesTheFirstOne() throws Exception {
        String token = signUp();
        OtpFile toOurs = new OtpFile().row("1", "2026-12-06", "AZONNALI FIZETÉS", "Invented Person", "-2000.0");
        saveOtp(toOurs, token);
        saveConfirmed(HEADER + TOPPED_UP.replace("2026-12-06", "2026-12-08"), named("Everyday", "HUF", false), token);
        assertEquals("OWN_TRANSFER Everyday", pair(of("Salary", token)));

        saveConfirmed(HEADER + TOPPED_UP, named("Ours", "HUF", true), token);
        assertEquals("JOINT_ACCOUNT Ours", pair(of("Salary", token)));
        assertEquals(null, pair(of("Everyday", token)));

        // without it, the first one is right again
        send(to("/api/statements/" + get("/api/statements", token).get(0).path("id").asLong()).DELETE(), token);
        assertEquals("OWN_TRANSFER Everyday", pair(of("Salary", token)));
    }

    @Test
    void anOwnTransferIsOutsideTrackingOnlyOnceTheOtherAccountsHaveThatDay() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + COFFEE, named("Everyday", "HUF", false), token);
        saveOtp(topUp(), token);
        assertEquals("NOT_UPLOADED", of("Salary", token).path("missingSide").asText());

        saveConfirmed(HEADER + COFFEE.replace("2026-12-0", "2026-12-1"), into(accountNamed("Everyday", token)), token);
        assertEquals("NOT_UPLOADED", of("Salary", token).path("missingSide").asText());
        saveConfirmed(HEADER + COFFEE.replace("12-01", "12-04").replace("12-02", "12-04")
                + COFFEE.replace("12-01", "12-07").replace("12-02", "12-07"), into(accountNamed("Everyday", token)), token);
        assertEquals("OUTSIDE", of("Salary", token).path("missingSide").asText());
    }

    private long accountNamed(String name, String token) throws Exception {
        return StreamSupport.stream(get("/api/bank-accounts", token).spliterator(), false)
                .filter(account -> account.path("name").asText().equals(name)).findFirst().orElseThrow().path("id").asLong();
    }

    @Test
    void anInvestmentWithoutItsAccountIsListedAsNotComplete() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + RENT, named("Everyday", "HUF", false), token);
        String path = "/api/transactions/" + of("Everyday", token).path("id").asLong() + "/category";
        put(path, "{\"categoryId\":%d,\"investedIn\":\"IBKR\"}".formatted(id("INVESTING", token)), token);
        assertEquals(0, withoutCategory(token));

        jdbc.update("update bank_transaction set invested_in = null");
        assertEquals(1, withoutCategory(token));
    }

    @Test
    void aPairCanBeUndoneFromBothSides() throws Exception {
        String token = signUp();
        String both = named("Forints", "HUF", false).replace("]", ",") + named("Euros", "EUR", false).substring(1);
        String undone = "[{\"row\":1,\"otherRow\":0},{\"row\":0,\"otherRow\":1}]";
        assertEquals(200, upload("/api/statements", (HEADER + FORINTS + EUROS).getBytes(), both, null, undone, token).statusCode());
        assertEquals(null, pair(of("Forints", token)));
    }
}
