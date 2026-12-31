package com.portfolio;

import com.fasterxml.jackson.databind.JsonNode;
import com.portfolio.entity.ExchangeRate;
import com.portfolio.repository.ExchangeRateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;

import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The figures of the Cash flow screen. All statements here are invented. */
class CashFlowApiTest extends StatementApiSupport {

    private static final String DECEMBER = "/api/cashflow?from=2026-12-01&to=2026-12-31";

    @Autowired
    private ExchangeRateRepository rates;

    @BeforeEach
    void setUp() {
        rates.deleteAll();
    }

    /** @param time also tells the pair of a transfer at Revolut */
    private static String row(String type, String time, String description, String amount, String fee, String currency) {
        return "%s,Current,%s,%s,%s,%s,%s,%s,COMPLETED,0.00%n".formatted(type, time, time, description, amount, fee, currency);
    }

    private static String account(String name, String currency, boolean joint) {
        return "[{\"currency\":\"%s\",\"newName\":\"%s\",\"joint\":%b}]".formatted(currency, name, joint);
    }

    /** @param categories the default category of each row, null for a row that needs none or gets none */
    private void saveWith(String choices, String token, List<String> rows, String... categories) throws Exception {
        List<String> chosen = IntStream.range(0, categories.length).filter(i -> categories[i] != null)
                .mapToObj(i -> "{\"row\":%d,\"categoryId\":%d%s}".formatted(i, standard(categories[i], token),
                        categories[i].equals("INVESTING") ? ",\"investedIn\":\"IBKR\"" : "")).toList();
        HttpResponse<String> response = upload("/api/statements?confirmed=true", HEADER + String.join("", rows), choices,
                chosen.toString(), token);
        assertEquals(200, response.statusCode(), response.body());
    }

    private long standard(String key, String token) {
        try {
            return StreamSupport.stream(get("/api/categories", token).spliterator(), false)
                    .filter(category -> category.path("standard").asText().equals(key)).findFirst().orElseThrow().path("id").asLong();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void rate(String day, String currency, String perEuro) {
        rates.save(new ExchangeRate(LocalDate.parse(day), currency, new BigDecimal(perEuro)));
    }

    private int status(String path, String token) throws Exception {
        return send(to(path).GET(), token).statusCode();
    }

    @Test
    void theFiguresFollowTheDefinitions(CapturedOutput output) throws Exception {
        String token = signUp();
        saveWith(account("Everyday", "HUF", false), token, List.of(
                row("Transfer", "2026-12-01 08:00:00", "Payment from Invented Firm", "10000.00", "0.00", "HUF"),
                row("Card Payment", "2026-12-02 08:00:00", "Bean Cafe", "-3000.00", "50.00", "HUF"),
                row("Transfer", "2026-12-03 08:00:00", "Transfer from Invented Friend", "1000.00", "0.00", "HUF"),
                row("Card Payment", "2026-12-04 08:00:00", "Corner Market", "-2500.00", "0.00", "HUF"),
                row("Transfer", "2026-12-05 08:00:00", "To Invented Broker", "-2000.00", "0.00", "HUF"),
                row("Transfer", "2026-12-06 08:00:00", "From Invented Broker", "400.00", "0.00", "HUF"),
                row("Card Payment", "2026-12-07 08:00:00", "Unknown Shop", "-700.00", "9.00", "HUF"),
                row("Card Payment", "2026-11-30 23:59:59", "Earlier Shop", "-111.00", "0.00", "HUF")),
                "SALARY", "EATING_OUT", "EATING_OUT", "GROCERIES", "INVESTING", "INVESTING", null, "GROCERIES");

        JsonNode flow = get(DECEMBER, token);

        assertEquals("HUF", flow.path("currency").asText());
        assertEquals("2026-12-01", flow.path("from").asText());
        assertEquals("2026-12-31", flow.path("to").asText());
        assertEquals(7, flow.path("transactions").asInt());
        assertEquals(10_000, flow.path("moneyIn").asDouble());
        assertEquals(4_550, flow.path("moneyOut").asDouble());
        assertEquals(5_450, flow.path("saved").asDouble());
        assertEquals(0.545, flow.path("savingsRate").asDouble());
        assertEquals(1_600, flow.path("invested").asDouble());
        assertEquals(50, flow.path("fees").asDouble());
        assertEquals(1, flow.path("withoutCategory").asInt());
        assertEquals(0, flow.path("withoutRate").asInt());
        JsonNode spending = flow.path("spending");
        assertEquals(2, spending.size());
        assertEquals("GROCERIES 2500.0", spending.get(0).path("standard").asText() + " " + spending.get(0).path("amount").asDouble());
        assertEquals("EATING_OUT 2000.0", spending.get(1).path("standard").asText() + " " + spending.get(1).path("amount").asDouble());
        assertEquals("SALARY 10000.0", flow.path("income").get(0).path("standard").asText() + " " + flow.path("income").get(0).path("amount").asDouble());
        assertFalse(spending.get(0).path("fixed").asBoolean());
        JsonNode november = flow.path("months").get(0);
        assertEquals("2026-11 111.0", november.path("month").asText() + " " + november.path("moneyOut").asDouble());
        assertEquals(4_550, flow.path("months").get(1).path("moneyOut").asDouble());
        assertEquals(1, flow.path("months").get(1).path("leftOut").asInt());
        // the data starts on the last day of November
        assertFalse(november.path("complete").asBoolean());
        assertEquals("[]", flow.path("changes").path("months").toString());
        assertFalse(output.getAll().contains("moneyIn="));
    }

    @Test
    void eachTransactionIsConvertedAtTheRateOfItsOwnDay() throws Exception {
        rate("2026-12-01", "HUF", "400");
        rate("2026-12-04", "HUF", "350");
        String token = signUp();
        saveWith(account("Euros", "EUR", false), token, List.of(
                row("Card Payment", "2026-12-02 08:00:00", "Bean Cafe", "-10.00", "0.00", "EUR"),
                row("Card Payment", "2026-12-04 08:00:00", "Bean Bar", "-10.00", "0.00", "EUR"),
                row("Card Payment", "2026-11-29 08:00:00", "Early Bird", "-10.00", "0.00", "EUR")),
                "EATING_OUT", "EATING_OUT", "EATING_OUT");

        assertEquals(7_500, get(DECEMBER, token).path("moneyOut").asDouble());

        // there is no rate for November
        JsonNode both = get("/api/cashflow?from=2026-11-01&to=2026-12-31", token);
        assertEquals(7_500, both.path("moneyOut").asDouble());
        assertEquals(1, both.path("withoutRate").asInt());
    }

    @Test
    void ownTransfersAndJointAccountsAreLeftOutWhileMoneyMovedToAJointOneIsSpending() throws Exception {
        String token = signUp();
        saveWith(account("First", "HUF", false), token, List.of(
                row("Transfer", "2026-12-05 08:00:00", "To Invented Person", "-3000.00", "20.00", "HUF"),
                row("Transfer", "2026-12-06 08:00:00", "To Invented Pair", "-5000.00", "0.00", "HUF"),
                row("Transfer", "2026-12-07 08:00:00", "From Invented Pair", "1000.00", "0.00", "HUF")));
        saveWith(account("Second", "HUF", false), token, List.of(
                row("Transfer", "2026-12-05 08:00:00", "Transfer from Invented Person", "3000.00", "0.00", "HUF")));
        saveWith(account("Ours", "HUF", true), token, List.of(
                row("Transfer", "2026-12-06 08:00:00", "Transfer from Invented Person", "5000.00", "0.00", "HUF"),
                row("Transfer", "2026-12-07 08:00:00", "To Invented Person", "-1000.00", "0.00", "HUF"),
                row("Card Payment", "2026-12-08 08:00:00", "Corner Market", "-800.00", "0.00", "HUF")),
                null, null, "GROCERIES");

        JsonNode flow = get(DECEMBER, token);

        assertEquals(0, flow.path("moneyIn").asDouble());
        assertTrue(flow.path("savingsRate").isNull());
        assertEquals(4_020, flow.path("moneyOut").asDouble());
        assertEquals(20, flow.path("fees").asDouble());
        assertEquals(1, flow.path("spending").size());
        assertEquals("JOINT_ACCOUNT", flow.path("spending").get(0).path("standard").asText());
        assertEquals(4_000, flow.path("spending").get(0).path("amount").asDouble());
        assertEquals(0, flow.path("withoutCategory").asInt());
        assertEquals(List.of("First", "Second"), StreamSupport.stream(flow.path("accounts").spliterator(), false)
                .map(account -> account.path("name").asText()).toList());
    }

    @Test
    void theSpendingOfAMonthIsComparedWithTheMonthsBefore() throws Exception {
        String token = signUp();
        saveWith(account("Everyday", "HUF", false), token, List.of(
                row("Card Payment", "2026-09-01 08:00:00", "Corner Market", "-100.00", "0.00", "HUF"),
                row("Card Payment", "2026-10-31 08:00:00", "Corner Market", "-200.00", "0.00", "HUF"),
                row("Card Payment", "2026-11-30 08:00:00", "Corner Market", "-400.00", "0.00", "HUF")),
                "GROCERIES", "GROCERIES", "GROCERIES");
        saveWith("[{\"currency\":\"HUF\",\"accountId\":%d}]".formatted(get("/api/bank-accounts", token).get(0).path("id").asLong()), token,
                List.of(row("Card Payment", "2026-10-10 08:00:00", "Bean Cafe", "-60.00", "0.00", "HUF")), "EATING_OUT");

        JsonNode changes = get("/api/cashflow?from=2026-11-01&to=2026-11-30", token).path("changes");

        assertEquals("[\"2026-09\",\"2026-10\"]", changes.path("months").toString());
        assertEquals(List.of("GROCERIES 400.0 150.0", "EATING_OUT 0.0 30.0"), StreamSupport.stream(changes.path("categories").spliterator(), false)
                .map(one -> one.path("standard").asText() + " " + one.path("amount").asDouble() + " " + one.path("usual").asDouble()).toList());
    }

    @Test
    void movesToAndFromPocketsCountNowhere() throws Exception {
        String token = signUp();
        saveConfirmed(WITH_POCKETS, NEW_CURRENT, token);

        JsonNode flow = get(DECEMBER, token);

        assertEquals(0, flow.path("moneyOut").asDouble());
        // the coffee, the rent and what the friend put into the pocket
        assertEquals(3, flow.path("withoutCategory").asInt());
    }

    @Test
    void oneAccountCanBeChosenButOnlyAPersonalOneOfTheUser() throws Exception {
        String token = signUp();
        saveWith(account("First", "HUF", false), token,
                List.of(row("Card Payment", "2026-12-05 08:00:00", "Bean Cafe", "-300.00", "0.00", "HUF")), "EATING_OUT");
        saveWith(account("Second", "HUF", false), token,
                List.of(row("Card Payment", "2026-12-06 08:00:00", "Bean Bar", "-500.00", "0.00", "HUF")), "EATING_OUT");
        saveWith(account("Ours", "HUF", true), token,
                List.of(row("Card Payment", "2026-12-07 08:00:00", "Bean Box", "-700.00", "0.00", "HUF")), "EATING_OUT");
        JsonNode list = get("/api/bank-accounts", token);

        JsonNode second = get(DECEMBER + "&account=" + list.get(1).path("id").asLong(), token);
        assertEquals(500, second.path("moneyOut").asDouble());
        assertEquals(2, second.path("accounts").size());

        assertEquals(404, status(DECEMBER + "&account=" + list.get(2).path("id").asLong(), token));
        assertEquals(404, status(DECEMBER + "&account=" + list.get(0).path("id").asLong(), signUp()));
        assertEquals(0, get(DECEMBER, signUp()).path("transactions").asInt());
        assertEquals(401, status(DECEMBER, null));
    }

    @Test
    void theDaysAreChecked() throws Exception {
        String token = signUp();

        assertEquals("The first day must not be after the last day",
                error(send(to("/api/cashflow?from=2026-12-02&to=2026-12-01").GET(), token)));
        assertEquals("Choose both the first and the last day", error(send(to("/api/cashflow?from=2026-12-02").GET(), token)));
        String range = "Choose days between 2000 and the end of next year";
        assertEquals(range, error(send(to("/api/cashflow?from=1999-12-31&to=2026-12-01").GET(), token)));
        assertEquals(range, error(send(to("/api/cashflow?from=2026-12-02&to=%2B999999999-12-31").GET(), token)));
        assertEquals(400, status("/api/cashflow?from=yesterday&to=2026-12-01", token));
    }

    @Test
    void anOtpStatementReachesToItsLastDayAlsoWithoutARowOnIt() throws Exception {
        String token = signUp();
        OtpFile file = new OtpFile().lastDay("2026-12-31").exported("2027-01-02")
                .row("1", "2026-12-06", OtpFile.CARD, "Bean Cafe", "-2000.0");
        assertEquals(200, upload("/api/statements", file.bytes(),
                "[{\"currency\":\"HUF\",\"newName\":\"Salary\",\"joint\":false,\"balance\":0}]", token).statusCode());

        JsonNode flow = get(DECEMBER, token);

        assertEquals("2026-12-31", flow.path("accounts").get(0).path("dataUntil").asText());
        assertEquals(0, flow.path("incomplete").size());
    }
}
