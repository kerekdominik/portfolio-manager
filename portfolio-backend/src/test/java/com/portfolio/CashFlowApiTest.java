package com.portfolio;

import com.fasterxml.jackson.databind.JsonNode;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.ExchangeRate;
import com.portfolio.entity.HoldingSnapshot;
import com.portfolio.entity.User;
import com.portfolio.entity.asset.Stock;
import com.portfolio.entity.enums.StandardCategory;
import com.portfolio.repository.ExchangeRateRepository;
import com.portfolio.repository.HoldingSnapshotRepository;
import com.portfolio.repository.StockRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;

import java.math.BigDecimal;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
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
    @Autowired
    private HoldingSnapshotRepository savedDays;
    @Autowired
    private StockRepository stocks;

    @BeforeEach
    void setUp() {
        rates.deleteAll();
        savedDays.deleteAll();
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

    private void saveDay(User user, long holding, String day, String quantity, String price) {
        HoldingSnapshot snapshot = new HoldingSnapshot(holding, LocalDate.parse(day));
        snapshot.setUser(user);
        snapshot.setAsset(stocks.save(new Stock("AAPL", "Apple", "NASDAQ")));
        snapshot.setQuantity(new BigDecimal(quantity));
        if (price != null) {
            snapshot.setPrice(new BigDecimal(price));
            snapshot.setPriceCurrency("USD");
        }
        savedDays.save(snapshot);
    }

    private static String withBalance(String type, String time, String description, String amount, String balance) {
        return "%s,Current,%s,%s,%s,%s,0.00,HUF,COMPLETED,%s%n".formatted(type, time, time, description, amount, balance);
    }

    @Test
    void theNetWorthIsOfTheUserOnlyAndWithoutJointAccounts(CapturedOutput output) throws Exception {
        rate("2026-01-02", "HUF", "400");
        rate("2026-01-02", "USD", "1");
        String token = signUp();
        saveWith(account("Everyday", "HUF", false), token, List.of(
                withBalance("Transfer", "2026-01-01 08:00:00", "Payment from Invented Firm", "10000.00", "15000.00"),
                withBalance("Card Payment", "2026-01-20 08:00:00", "Corner Market", "-1000.00", "14000.00"),
                withBalance("Transfer", "2026-02-10 08:00:00", "To Invented Person", "-3000.00", "11000.00"),
                withBalance("Card Payment", "2026-02-28 08:00:00", "Corner Market", "-1000.00", "10000.00")),
                "SALARY", "GROCERIES", "OWN_TRANSFER", "GROCERIES");
        saveWith(account("Ours", "HUF", true), token, List.of(
                withBalance("Card Payment", "2026-02-05 08:00:00", "Corner Market", "-800.00", "99200.00"),
                // so the transfer cannot have gone here
                withBalance("Card Payment", "2026-02-12 08:00:00", "Corner Market", "-200.00", "99000.00")), "GROCERIES", "GROCERIES");
        User user = accounts.findAll().stream().map(BankAccount::getUser).max(Comparator.comparing(User::getId)).orElseThrow();
        String other = signUp();
        saveWith(account("Theirs", "HUF", false), other, List.of(
                withBalance("Card Payment", "2026-02-05 08:00:00", "Corner Market", "-1.00", "500.00")), "GROCERIES");
        saveDay(user, 901, "2026-01-10", "2", "10");
        saveDay(user, 901, "2026-02-27", "2", "11");
        saveDay(user, 902, "2026-02-11", "1", null);
        saveDay(user, 903, "2026-02-11", "1", null);
        saveDay(user, 903, "2026-02-12", "1", "5");
        saveDay(user, 901, "2026-03-01", "2", "90");

        JsonNode worth = get("/api/cashflow?from=2026-02-01&to=2026-02-28", token).path("netWorth");

        assertEquals("2026-02-28 2026-01-10", worth.path("day").asText() + " " + worth.path("portfolioSince").asText());
        assertEquals(10_000, worth.path("cash").asDouble());
        assertEquals(27 * 400, worth.path("portfolio").asDouble());
        assertEquals(20_800, worth.path("total").asDouble());
        assertEquals(3_000, worth.path("movedOut").asDouble());
        assertEquals(5 * 400, worth.path("newlyTracked").asDouble());
        assertEquals(2 * 400 - 1_000, worth.path("gain").asDouble());
        assertFalse(worth.path("marketGainsMissing").asBoolean());
        assertEquals(1, worth.path("withoutPrice").asInt());
        assertEquals("2026-01-02", worth.path("oldRateDay").asText());
        assertEquals(10, worth.at("/runway/months").asDouble());
        assertEquals(2, worth.at("/runway/fullMonths").asInt());
        assertEquals(List.of("2026-01 14000.0 8000.0", "2026-02 10000.0 10800.0"), StreamSupport.stream(worth.path("months").spliterator(), false)
                .map(one -> one.path("month").asText() + " " + one.path("cash").asDouble() + " " + one.path("portfolio").asDouble()).toList());

        JsonNode theirs = get("/api/cashflow?from=2026-02-01&to=2026-02-28", other).path("netWorth");
        assertEquals("500.0 0.0", theirs.path("cash").asDouble() + " " + theirs.path("portfolio").asDouble());
        assertTrue(get("/api/cashflow?joint=true", token).path("netWorth").isNull());
        assertTrue(get("/api/cashflow?account=" + get("/api/bank-accounts", token).get(0).path("id").asLong(), token).path("netWorth").isNull());
        assertFalse(output.getAll().contains("cash=1"));
    }

    @Test
    void investedMoneyIsOnTheWayUntilItComesBack() throws Exception {
        rate("2026-01-02", "HUF", "400");
        rate("2026-01-02", "USD", "1");
        String token = signUp();
        saveWith(account("Everyday", "HUF", false), token, List.of(
                withBalance("Transfer", "2026-01-01 08:00:00", "Payment from Invented Firm", "10000.00", "10000.00"),
                withBalance("Transfer", "2026-02-10 08:00:00", "To Invented Broker", "-3000.00", "7000.00"),
                withBalance("Transfer", "2026-02-12 08:00:00", "From Invented Broker", "500.00", "7500.00"),
                withBalance("Transfer", "2026-02-20 08:00:00", "To Invented Person", "-1000.00", "6500.00")),
                "SALARY", "INVESTING", "INVESTING", "INVESTING");
        // the last one went to an account of the user after all
        saveWith(account("Second", "HUF", false), token, List.of(
                withBalance("Transfer", "2026-02-20 08:00:00", "Transfer from Invented Person", "1000.00", "1000.00")));
        User user = accounts.findAll().stream().map(BankAccount::getUser).max(Comparator.comparing(User::getId)).orElseThrow();
        saveDay(user, 911, "2026-01-10", "0", "10");

        JsonNode worth = get("/api/cashflow?from=2026-02-01&to=2026-02-28", token).path("netWorth");

        assertEquals("7500.0 0.0 2500.0 0.0 0.0", List.of("cash", "brokerCash", "onTheWay", "notInBank", "gain").stream()
                .map(figure -> String.valueOf(worth.path(figure).asDouble())).collect(Collectors.joining(" ")));
        assertEquals(10_000, worth.path("total").asDouble());
        assertEquals(2_500, worth.at("/months/1/inTransit").asDouble());
    }

    private static String payments(long category, String rest) {
        return "/api/cashflow/categories/" + category + "?from=2026-12-01&to=2026-12-31" + rest;
    }

    private static List<String> amounts(JsonNode payments) {
        return StreamSupport.stream(payments.spliterator(), false).map(payment -> payment.at("/transaction/day").asText() + " "
                + payment.at("/transaction/amount").asDouble() + " " + payment.at("/transaction/currency").asText() + " "
                + (payment.path("converted").isNull() ? null : payment.path("converted").asDouble())).toList();
    }

    private double spentOn(String category, String token) throws Exception {
        return StreamSupport.stream(get(DECEMBER, token).path("spending").spliterator(), false)
                .filter(one -> one.path("standard").asText().equals(category)).findFirst().orElseThrow().path("amount").asDouble();
    }

    @Test
    void thePaymentsOfACategoryMakeUpItsFigure(CapturedOutput output) throws Exception {
        rate("2026-12-04", "HUF", "400");
        String token = signUp();
        saveWith(account("First", "HUF", false), token, List.of(
                row("Card Payment", "2026-12-02 08:00:00", "Corner Market", "-2500.00", "30.00", "HUF"),
                row("Card Refund", "2026-12-03 08:00:00", "Corner Market", "400.00", "0.00", "HUF"),
                row("Transfer", "2026-12-05 08:00:00", "To Invented Person", "-3000.00", "0.00", "HUF"),
                row("Transfer", "2026-12-06 08:00:00", "To Invented Pair", "-5000.00", "0.00", "HUF"),
                row("Card Payment", "2026-12-07 08:00:00", "Bean Cafe", "-70.00", "0.00", "HUF"),
                row("Card Payment", "2026-11-30 23:59:59", "Corner Market", "-111.00", "0.00", "HUF")),
                "GROCERIES", "GROCERIES", "GROCERIES", "GROCERIES", "EATING_OUT", "GROCERIES");
        // the other sides, so two of the transfers are pairs whatever their category is
        saveWith(account("Second", "HUF", false), token, List.of(
                row("Transfer", "2026-12-05 08:00:00", "Transfer from Invented Person", "3000.00", "0.00", "HUF")));
        saveWith(account("Ours", "HUF", true), token, List.of(
                row("Transfer", "2026-12-06 08:00:00", "Transfer from Invented Person", "5000.00", "0.00", "HUF"),
                row("Card Payment", "2026-12-08 08:00:00", "Corner Market", "-800.00", "0.00", "HUF")),
                null, "GROCERIES");
        saveWith(account("Euros", "EUR", false), token, List.of(
                row("Card Payment", "2026-12-01 08:00:00", "Early Bird", "-3.00", "0.00", "EUR"),
                row("Card Payment", "2026-12-31 23:59:59", "Night Market", "-10.00", "0.00", "EUR")),
                "GROCERIES", "GROCERIES");

        JsonNode groceries = get(payments(standard("GROCERIES", token), ""), token);

        assertEquals("GROCERIES 6100.0", groceries.at("/category/standard").asText() + " " + groceries.at("/category/amount").asDouble());
        assertEquals(spentOn("GROCERIES", token), groceries.at("/category/amount").asDouble());
        assertEquals("HUF", groceries.path("currency").asText());
        assertEquals("2026-12-01 2026-12-31", groceries.path("from").asText() + " " + groceries.path("to").asText());
        assertEquals(List.of("2026-12-31 -10.0 EUR -4000.0", "2026-12-03 400.0 HUF 400.0", "2026-12-02 -2500.0 HUF -2500.0",
                "2026-12-01 -3.0 EUR null"), amounts(groceries.path("payments")));
        assertEquals(1, groceries.path("withoutRate").asInt());
        assertFalse(groceries.path("more").asBoolean());
        assertTrue(groceries.path("accountName").isNull());
        JsonNode first = groceries.at("/payments/2/transaction");
        assertEquals("Corner Market First SHOP 30.0", first.path("shop").asText() + " " + first.path("accountName").asText() + " "
                + first.path("rememberedBy").asText() + " " + first.path("fee").asDouble());

        JsonNode joint = get(payments(standard("JOINT_ACCOUNT", token), ""), token);
        assertEquals(List.of("2026-12-06 -5000.0 HUF -5000.0"), amounts(joint.path("payments")));
        assertEquals(spentOn("JOINT_ACCOUNT", token), joint.at("/category/amount").asDouble());
        assertEquals("JOINT_ACCOUNT", joint.at("/payments/0/transaction/pair/type").asText());
        assertFalse(output.getAll().contains("shop=Corner"));
    }

    @Test
    void aCorrectedPaymentLeavesItsCategory() throws Exception {
        String token = signUp();
        saveWith(account("First", "HUF", false), token, List.of(
                row("Card Payment", "2026-12-02 08:00:00", "Corner Market", "-300.00", "0.00", "HUF"),
                row("Card Payment", "2026-12-03 08:00:00", "Corner Market", "-200.00", "0.00", "HUF")), "GROCERIES", "GROCERIES");
        long groceries = standard("GROCERIES", token);
        long id = get(payments(groceries, ""), token).at("/payments/0/transaction/id").asLong();

        assertEquals(200, put("/api/transactions/" + id + "/category",
                "{\"categoryId\":" + standard("SHOPPING", token) + ",\"all\":true}", token).statusCode());

        JsonNode left = get(payments(groceries, ""), token);
        assertEquals(0, left.path("payments").size());
        assertEquals(0, left.at("/category/amount").asDouble());
        assertEquals(500, get(payments(standard("SHOPPING", token), ""), token).at("/category/amount").asDouble());
    }

    @Test
    void thePaymentsOfACategoryAreGivenToTheirUserOnly() throws Exception {
        String token = signUp();
        saveWith(account("First", "HUF", false), token,
                List.of(row("Card Payment", "2026-12-05 08:00:00", "Bean Cafe", "-300.00", "0.00", "HUF")), "EATING_OUT");
        saveWith(account("Second", "HUF", false), token,
                List.of(row("Card Payment", "2026-12-06 08:00:00", "Bean Bar", "-500.00", "0.00", "HUF")), "EATING_OUT");
        saveWith(account("Ours", "HUF", true), token,
                List.of(row("Card Payment", "2026-12-07 08:00:00", "Bean Box", "-700.00", "0.00", "HUF")), "EATING_OUT");
        long eatingOut = standard("EATING_OUT", token);
        JsonNode list = get("/api/bank-accounts", token);

        JsonNode second = get(payments(eatingOut, "&account=" + list.get(1).path("id").asLong()), token);
        assertEquals(List.of("2026-12-06 -500.0 HUF -500.0"), amounts(second.path("payments")));
        assertEquals("Second", second.path("accountName").asText());

        String stranger = signUp();
        long pets = json.readTree(send(to("/api/categories").header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers
                .ofString("{\"name\":\"Pets\",\"type\":\"SPENDING\",\"fixed\":false}")), token).body()).path("id").asLong();
        assertEquals(200, status(payments(pets, ""), token));
        assertEquals(404, status(payments(pets, ""), stranger));
        assertEquals(404, status(payments(999_999, ""), token));
        assertEquals(404, status(payments(eatingOut, "&account=" + list.get(2).path("id").asLong()), token));
        assertEquals(404, status(payments(eatingOut, "&account=" + list.get(0).path("id").asLong()), stranger));
        assertEquals(0, get(payments(eatingOut, ""), stranger).path("payments").size());
        assertEquals(401, status(payments(eatingOut, ""), null));
        // neither income nor spending, so it is no category of the screen
        assertEquals(404, status(payments(standard("OWN_TRANSFER", token), ""), token));

        assertEquals(400, status(payments(eatingOut, "&page=-1"), token));
        assertEquals(0, get(payments(eatingOut, "&page=2147483647"), token).path("payments").size());
        assertEquals("The first day must not be after the last day",
                error(send(to("/api/cashflow/categories/" + eatingOut + "?from=2026-12-02&to=2026-12-01").GET(), token)));
    }

    private static final String JOINT = DECEMBER + "&joint=true";
    private static final long NO_ACCOUNT = 999_999;

    private long accountId(String name, String token) throws Exception {
        return StreamSupport.stream(get("/api/bank-accounts", token).spliterator(), false)
                .filter(account -> account.path("name").asText().equals(name)).findFirst().orElseThrow().path("id").asLong();
    }

    private static String contributions(JsonNode from) {
        return from.at("/contributions/byUser").asDouble() + " " + from.at("/contributions/byOthers").asDouble();
    }

    /** Someone who paid 5000 into the joint account and got 1000 back, while others paid in 2000. */
    private String withAJointAccount() throws Exception {
        String token = signUp();
        saveWith(account("First", "HUF", false), token, List.of(
                row("Transfer", "2026-12-06 08:00:00", "To Invented Pair", "-5000.00", "0.00", "HUF"),
                row("Transfer", "2026-12-07 08:00:00", "From Invented Pair", "1000.00", "0.00", "HUF"),
                row("Card Payment", "2026-12-08 08:00:00", "Bean Cafe", "-90.00", "0.00", "HUF")), null, null, "EATING_OUT");
        saveWith(account("Ours", "HUF", true), token, List.of(
                row("Transfer", "2026-12-06 08:00:00", "Transfer from Invented Person", "5000.00", "0.00", "HUF"),
                row("Transfer", "2026-12-07 08:00:00", "To Invented Person", "-1000.00", "0.00", "HUF"),
                row("Topup", "2026-12-08 08:00:00", "Payment from Invented Other", "2000.00", "4.00", "HUF"),
                row("Transfer", "2026-12-09 08:00:00", "Payment from Bean Works Ltd.", "700.00", "0.00", "HUF"),
                row("Card Payment", "2026-12-10 08:00:00", "Corner Market", "-800.00", "10.00", "HUF"),
                row("Card Refund", "2026-12-11 08:00:00", "Corner Market", "300.00", "0.00", "HUF"),
                row("Card Payment", "2026-12-12 08:00:00", "Unknown Shop", "-70.00", "0.00", "HUF"),
                row("Transfer", "2026-12-13 08:00:00", "To Invented Landlord", "-400.00", "0.00", "HUF")),
                null, null, null, "SALARY", "GROCERIES", "GROCERIES", null, "HOUSING");
        return token;
    }

    @Test
    void aJointAccountHasACashFlowOfItsOwnWithWhatWasPaidIn(CapturedOutput output) throws Exception {
        String token = withAJointAccount();

        JsonNode flow = get(JOINT, token);

        assertEquals("4000.0 2000.0", contributions(flow));
        assertEquals("4000.0 2000.0", contributions(flow.path("months").get(0)));
        // what was paid in and the salary
        assertEquals(6_700, flow.path("moneyIn").asDouble());
        assertEquals(6_700, flow.path("months").get(0).path("moneyIn").asDouble());
        assertEquals(1, flow.path("income").size());
        assertEquals(700, flow.path("income").get(0).path("amount").asDouble());
        assertEquals(List.of("GROCERIES 500.0", "HOUSING 400.0"), StreamSupport.stream(flow.path("spending").spliterator(), false)
                .map(one -> one.path("standard").asText() + " " + one.path("amount").asDouble()).toList());
        assertEquals(14, flow.path("fees").asDouble());
        assertEquals(914, flow.path("moneyOut").asDouble());
        assertEquals(5_786, flow.path("saved").asDouble());
        assertEquals(0, flow.path("invested").asDouble());
        assertTrue(flow.path("savingsRate").isNull());
        assertEquals("1 0.0 70.0", flow.path("withoutCategory").asInt() + " " + flow.path("uncategorisedIn").asDouble() + " " + flow.path("uncategorisedOut").asDouble());
        assertEquals("Ours", flow.path("accounts").get(0).path("name").asText());
        assertEquals(1, flow.path("accounts").size());
        assertTrue(flow.path("hasJointAccount").asBoolean());
        assertFalse(flow.toString().contains("I***"));
        assertFalse(output.getAll().contains("byOthers="));
    }

    @Test
    void thePersonalViewOnlySaysThatThereIsAJointAccount() throws Exception {
        String token = withAJointAccount();

        JsonNode personal = get(DECEMBER, token);

        assertEquals("0.0 4090.0", personal.path("moneyIn").asDouble() + " " + personal.path("moneyOut").asDouble());
        assertTrue(personal.path("hasJointAccount").asBoolean());
        assertTrue(personal.path("contributions").isNull());
        assertTrue(personal.path("balance").isNull());
        assertTrue(personal.path("months").get(0).path("contributions").isNull());
        assertEquals("First", personal.path("accounts").get(0).path("name").asText());
        assertFalse(get(DECEMBER, signUp()).path("hasJointAccount").asBoolean());
    }

    @Test
    void thePaymentsOfACategoryCanBeThoseOfTheJointAccount() throws Exception {
        String token = withAJointAccount();

        JsonNode groceries = get(payments(standard("GROCERIES", token), "&joint=true"), token);

        assertEquals(500, groceries.at("/category/amount").asDouble());
        assertEquals(List.of("2026-12-11 300.0 HUF 300.0", "2026-12-10 -800.0 HUF -800.0"), amounts(groceries.path("payments")));
        assertEquals(0, get(payments(standard("GROCERIES", token), ""), token).path("payments").size());
        assertEquals("Ours", get(payments(standard("GROCERIES", token), "&joint=true&account=" + accountId("Ours", token)), token)
                .path("accountName").asText());
    }

    @Test
    void theJointViewIsOnlyOfJointAccountsOfTheUser() throws Exception {
        String token = withAJointAccount();
        long first = accountId("First", token);
        long ours = accountId("Ours", token);
        String stranger = signUp();
        saveWith(account("Theirs", "HUF", true), stranger,
                List.of(row("Card Payment", "2026-12-05 08:00:00", "Bean Cafe", "-300.00", "0.00", "HUF")), "EATING_OUT");

        for (String path : List.of(JOINT, payments(standard("GROCERIES", token), "&joint=true"))) {
            assertEquals(200, status(path + "&account=" + ours, token));
            assertEquals(404, status(path + "&account=" + first, token));
            assertEquals(404, status(path + "&account=" + NO_ACCOUNT, token));
            assertEquals(404, status(path + "&account=" + ours, stranger));
            assertEquals(404, status(path, signUp()));
            assertEquals(401, status(path, null));
        }
        assertEquals("0.0 0.0", contributions(get(JOINT, stranger)));
        assertEquals(300, get(JOINT, stranger).path("moneyOut").asDouble());
        assertEquals(400, status(DECEMBER + "&joint=maybe", token));
    }

    private JsonNode listed(String day, String token) throws Exception {
        return StreamSupport.stream(get("/api/transactions?account=" + accountId("Ours", token), token).path("transactions").spliterator(), false)
                .filter(transaction -> transaction.path("day").asText().equals(day)).findFirst().orElseThrow();
    }

    private HttpResponse<String> mark(JsonNode transaction, String body, String token) throws Exception {
        return put("/api/transactions/" + transaction.path("id").asLong() + "/contribution", body, token);
    }

    @Test
    void theUserSaysWhichPaymentsIntoTheJointAccountAreTheirs(CapturedOutput output) throws Exception {
        String token = withAJointAccount();
        JsonNode topUp = listed("2026-12-08", token);
        assertEquals("BY_OTHERS", topUp.path("contribution").asText());
        assertTrue(topUp.path("partner").isNull());
        assertTrue(topUp.path("categoryId").isNull());

        HttpResponse<String> marked = mark(topUp, "{\"byUser\":true}", token);

        assertEquals(200, marked.statusCode(), marked.body());
        assertEquals("BY_USER", json.readTree(marked.body()).path("contribution").asText());
        assertEquals("6000.0 0.0", contributions(get(JOINT, token)));

        // the same statement again, and one that has more
        String again = row("Topup", "2026-12-08 08:00:00", "Payment from Invented Other", "2000.00", "4.00", "HUF");
        String existing = "[{\"currency\":\"HUF\",\"accountId\":%d}]".formatted(accountId("Ours", token));
        assertEquals(1, saveConfirmed(HEADER + again + row("Topup", "2026-12-14 08:00:00", "Payment from Invented Other", "50.00", "0.00", "HUF"),
                existing, token));
        assertEquals("6000.0 50.0", contributions(get(JOINT, token)));

        assertEquals(200, mark(topUp, "{\"byUser\":false}", token).statusCode());
        assertEquals("4000.0 2050.0", contributions(get(JOINT, token)));
        assertFalse(output.getAll().contains("partner="));
    }

    @Test
    void aMarkGoesBeforeACategoryAndAPairBeforeTheMark() throws Exception {
        String token = withAJointAccount();
        JsonNode salary = listed("2026-12-09", token);
        assertEquals("NONE", salary.path("contribution").asText());
        assertEquals("Bean Works Ltd.", salary.path("partner").asText());

        assertEquals(200, mark(salary, "{\"byUser\":true}", token).statusCode());
        JsonNode flow = get(JOINT, token);
        assertEquals("4700.0 2000.0", contributions(flow));
        assertEquals(0, flow.path("income").size());
        assertEquals(0, get(payments(standard("SALARY", token), "&joint=true"), token).path("payments").size());

        // its other side arrives later
        saveWith("[{\"currency\":\"HUF\",\"accountId\":%d}]".formatted(accountId("First", token)), token,
                List.of(row("Transfer", "2026-12-09 08:00:00", "To Invented Pair", "-700.00", "0.00", "HUF")));
        assertEquals("4700.0 2000.0", contributions(get(JOINT, token)));
        JsonNode paired = listed("2026-12-09", token);
        assertEquals("CONTRIBUTION", paired.at("/pair/type").asText());
        assertTrue(paired.path("contribution").isNull());
        assertEquals("Only a payment into a joint account without another side can be marked", error(mark(paired, "{\"byUser\":false}", token)));
    }

    @Test
    void onlyAPaymentIntoAJointAccountOfTheUserCanBeMarked() throws Exception {
        String token = withAJointAccount();
        String mine = "{\"byUser\":true}";
        JsonNode topUp = listed("2026-12-08", token);

        assertEquals(404, mark(topUp, mine, signUp()).statusCode());
        assertEquals("4000.0 2000.0", contributions(get(JOINT, token)));
        assertEquals(400, mark(topUp, "{}", token).statusCode());
        assertEquals(400, mark(topUp, "{\"byUser\":\"perhaps\"}", token).statusCode());
        String refused = "Only a payment into a joint account without another side can be marked";
        assertEquals(refused, error(mark(listed("2026-12-10", token), mine, token)));
        assertEquals(refused, error(mark(listed("2026-12-13", token), mine, token)));
        JsonNode personal = get("/api/transactions?account=" + accountId("First", token), token).path("transactions").get(0);
        assertTrue(personal.path("contribution").isNull());
        assertEquals(refused, error(mark(personal, mine, token)));
    }

    @Test
    void whatOthersPaidInNeedsNoCategory() throws Exception {
        String token = withAJointAccount();

        assertEquals(List.of("Unknown Shop"), StreamSupport.stream(get("/api/transactions?withoutCategory=true&account=" + accountId("Ours", token), token)
                .path("transactions").spliterator(), false).map(transaction -> transaction.path("shop").asText()).toList());
    }

    private static String balanceRow(String product, String type, String time, String description, String amount, String currency, String balance) {
        return "%s,%s,%s,%s,%s,%s,0.00,%s,COMPLETED,%s%n".formatted(type, product, time, time, description, amount, currency, balance);
    }

    @Test
    void theBalanceIsThatOfTheNewestDataWithItsPockets() throws Exception {
        rate("2026-12-01", "HUF", "400");
        rate("2026-12-20", "HUF", "350");
        String token = signUp();
        saveConfirmed(HEADER + balanceRow("Current", "Card Payment", "2026-12-02 08:00:00", "Bean Cafe", "-10.00", "EUR", "90.00")
                + balanceRow("Current", "Transfer", "2026-12-20 08:00:00", "To pocket EUR Trips from EUR", "-20.00", "EUR", "70.00")
                + balanceRow("Savings", "Transfer", "2026-12-20 08:00:00", "To pocket EUR Trips from EUR", "20.00", "EUR", "20.00"),
                account("Ours", "EUR", true), token);
        long ours = accountId("Ours", token);

        // whatever the period is
        JsonNode one = get("/api/cashflow?from=2026-12-01&to=2026-12-05&joint=true", token).path("balance");
        assertEquals("{\"amount\":31500.0,\"accounts\":[{\"accountId\":%d,\"day\":\"2026-12-20\",\"amount\":90.0,\"converted\":31500.0}]}".formatted(ours),
                "{\"amount\":%s,\"accounts\":[{\"accountId\":%d,\"day\":\"%s\",\"amount\":%s,\"converted\":%s}]}".formatted(one.path("amount").asDouble(),
                        one.at("/accounts/0/accountId").asLong(), one.at("/accounts/0/day").asText(), one.at("/accounts/0/amount").asDouble(),
                        one.at("/accounts/0/converted").asDouble()));

        saveConfirmed(HEADER + balanceRow("Current", "Card Payment", "2026-12-02 08:00:00", "Bean Bar", "-10.00", "HUF", "500.00"),
                account("Home", "HUF", true), token);
        JsonNode both = get(JOINT, token);
        assertEquals("32000.0 2", both.at("/balance/amount").asDouble() + " " + both.at("/balance/accounts").size());
        JsonNode home = get(JOINT + "&account=" + accountId("Home", token), token);
        assertEquals("500.0 1 2", home.at("/balance/amount").asDouble() + " " + home.at("/balance/accounts").size() + " " + home.path("accounts").size());
    }

    private static String fromFriend(String day, String amount) {
        return row("Transfer", day + " 08:00:00", "Transfer from Invented Friend", amount, "0.00", "HUF");
    }

    private String into(String account, String token) throws Exception {
        return "[{\"currency\":\"HUF\",\"accountId\":%d}]".formatted(accountId(account, token));
    }

    private int categorise(JsonNode transaction, String category, boolean all, String token) throws Exception {
        return put("/api/transactions/" + transaction.path("id").asLong() + "/category",
                "{\"categoryId\":%d,\"all\":%b}".formatted(standard(category, token), all), token).statusCode();
    }

    private JsonNode personalRow(String token) throws Exception {
        return get("/api/transactions?account=" + accountId("First", token), token).path("transactions").get(0);
    }

    @Test
    void whatIsRememberedElsewhereLeavesPaymentsIntoAJointAccountAlone() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + fromFriend("2026-12-01", "10.00"), account("First", "HUF", false), token);
        saveConfirmed(HEADER + fromFriend("2026-12-02", "100.00"), account("Ours", "HUF", true), token);

        assertEquals(200, categorise(personalRow(token), "OTHER_INCOME", true, token));
        assertEquals("0.0 100.0", contributions(get(JOINT, token)));

        // on upload, while the personal account gets it
        String next = HEADER + fromFriend("2026-12-03", "50.00");
        JsonNode previewed = preview(next, into("Ours", token), token).at("/0/parts/0/rows/0");
        assertTrue(previewed.path("paidIn").asBoolean());
        assertTrue(previewed.path("categorisable").asBoolean());
        assertTrue(previewed.path("categoryId").isNull());
        assertTrue(previewed.path("rememberedBy").isNull());
        assertTrue(preview(next, account("New", "HUF", true), token).at("/0/parts/0/rows/0/paidIn").asBoolean());
        JsonNode personal = preview(next, into("First", token), token).at("/0/parts/0/rows/0");
        assertFalse(personal.path("paidIn").asBoolean());
        assertEquals(standard("OTHER_INCOME", token), personal.path("categoryId").asLong());
        saveConfirmed(next, into("Ours", token), token);
        assertEquals("0.0 150.0", contributions(get(JOINT, token)));

        // changing what is remembered
        long remembered = get("/api/remembered-categories", token).get(0).path("id").asLong();
        assertEquals(204, put("/api/remembered-categories/" + remembered, "{\"categoryId\":%d}".formatted(standard("SALARY", token)), token).statusCode());
        assertEquals("0.0 150.0", contributions(get(JOINT, token)));
        assertEquals(10, get(DECEMBER, token).path("moneyIn").asDouble());
    }

    @Test
    void aCategoryChosenForAPaymentIntoAJointAccountIsOfThatPaymentOnly() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + fromFriend("2026-12-01", "10.00"), account("First", "HUF", false), token);
        String rows = HEADER + fromFriend("2026-12-02", "100.00") + fromFriend("2026-12-03", "50.00");
        HttpResponse<String> saved = upload("/api/statements?confirmed=true", rows, account("Ours", "HUF", true),
                "[{\"row\":0,\"categoryId\":%d,\"all\":true}]".formatted(standard("SALARY", token)), token);
        assertEquals(200, saved.statusCode(), saved.body());

        assertEquals("0.0 50.0", contributions(get(JOINT, token)));
        assertEquals(100, get(JOINT, token).at("/income/0/amount").asDouble());
        assertEquals("[]", get("/api/remembered-categories", token).toString());
        assertTrue(personalRow(token).path("categoryId").isNull());

        JsonNode other = listed("2026-12-03", token);
        assertTrue(other.path("rememberedBy").isNull());
        assertEquals(200, categorise(other, "SALARY", true, token));
        assertEquals("[]", get("/api/remembered-categories", token).toString());
        assertTrue(personalRow(token).path("categoryId").isNull());
    }

    @Test
    void aPaymentWithACategoryCanBecomeAContributionOfOthersAgain() throws Exception {
        String token = withAJointAccount();
        JsonNode salary = listed("2026-12-09", token);

        HttpResponse<String> marked = mark(salary, "{\"byUser\":false}", token);

        assertEquals("BY_OTHERS", json.readTree(marked.body()).path("contribution").asText());
        JsonNode flow = get(JOINT, token);
        assertEquals("4000.0 2700.0", contributions(flow));
        assertEquals(0, flow.path("income").size());
    }

    @Test
    void theRememberedCategoriesTellNothingOfAPaymentIntoAJointAccount() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + fromFriend("2026-12-01", "10.00"), account("First", "HUF", false), token);
        saveConfirmed(HEADER + fromFriend("2026-12-02", "100.00"), account("Ours", "HUF", true), token);
        assertEquals(200, put("/api/uncategorised", "{\"transactionIds\":[%d],\"decideEachTime\":true}"
                .formatted(personalRow(token).path("id").asLong()), token).statusCode());

        JsonNode remembered = get("/api/remembered-categories", token).get(0);
        assertEquals("2026-12-01 10.0 1", remembered.path("lastDay").asText() + " " + remembered.path("lastAmount").asDouble() + " " + remembered.path("transactions").asInt());

        assertEquals(204, send(to("/api/bank-accounts/" + accountId("First", token)).DELETE(), token).statusCode());
        JsonNode onlyJoint = get("/api/remembered-categories", token).get(0);
        assertTrue(onlyJoint.path("partner").isNull());
        assertTrue(onlyJoint.path("lastDay").isNull());
        assertEquals(0, onlyJoint.path("transactions").asInt());
    }

    @Test
    void aTopUpOfRevolutFromTheJointAccountGoesBackToTheUser() throws Exception {
        String token = signUp();
        OtpFile file = new OtpFile().row("1", "2026-12-06", OtpFile.CARD, "Revolut**1234*", "-2000.0")
                .row("2", "2026-12-07", OtpFile.CARD, "Bean Cafe", "-300.0");
        assertEquals(200, upload("/api/statements", file.bytes(),
                "[{\"currency\":\"HUF\",\"newName\":\"Ours\",\"joint\":true,\"balance\":700}]", token).statusCode());

        JsonNode flow = get(JOINT, token);
        assertEquals("-2000.0 0.0", contributions(flow));
        assertEquals(0, flow.path("moneyOut").asDouble());
        assertEquals(700, flow.at("/balance/amount").asDouble());
    }

    private void categorise(String shop, long category, String token) throws Exception {
        for (JsonNode transaction : get("/api/transactions", token).path("transactions")) {
            if (transaction.path("shop").asText().equals(shop)) {
                assertEquals(200, put("/api/transactions/" + transaction.path("id").asLong() + "/category",
                        "{\"categoryId\":%d,\"all\":false}".formatted(category), token).statusCode());
            }
        }
    }

    @Test
    void aCategoryShowsWhatItIsMadeOf() throws Exception {
        String token = signUp();
        long transport = standard("TRANSPORT", token);
        long fuel = subcategory("Fuel", transport, token);
        long tickets = subcategory("Tickets", transport, token);
        long unused = subcategory("Unused", transport, token);
        saveWith(account("Everyday", "HUF", false), token, List.of(
                row("Card Payment", "2026-12-01 08:00:00", "Bean Petrol", "-900.00", "0.00", "HUF"),
                row("Card Payment", "2026-12-02 08:00:00", "Bean Tram", "-350.00", "0.00", "HUF"),
                row("Card Payment", "2026-12-03 08:00:00", "Bean Taxi", "-200.00", "0.00", "HUF"),
                row("Card Payment", "2026-12-04 08:00:00", "Corner Market", "-1000.00", "0.00", "HUF")),
                "TRANSPORT", "TRANSPORT", "TRANSPORT", "GROCERIES");
        JsonNode flat = get(DECEMBER, token);
        assertEquals("[]", flat.at("/spending/0/subcategories").toString());
        assertEquals(1_450, flat.at("/spending/0/own").asDouble());

        categorise("Bean Petrol", fuel, token);
        categorise("Bean Tram", tickets, token);

        JsonNode flow = get(DECEMBER, token);
        assertEquals(2_450, flow.path("moneyOut").asDouble());
        assertEquals(List.of(transport, standard("GROCERIES", token)), StreamSupport.stream(flow.path("spending").spliterator(), false)
                .map(one -> one.path("id").asLong()).toList());
        JsonNode whole = flow.at("/spending/0");
        assertEquals("1450.0 200.0", whole.path("amount").asDouble() + " " + whole.path("own").asDouble());
        assertEquals("[{\"id\":%d,\"name\":\"Fuel\",\"fixed\":false,\"amount\":900.0},{\"id\":%d,\"name\":\"Tickets\",\"fixed\":false,\"amount\":350.0}]"
                .formatted(fuel, tickets), whole.path("subcategories").toString());

        JsonNode all = get(payments(transport, ""), token);
        assertEquals(whole, all.path("category"));
        assertTrue(all.path("subcategory").isNull());
        assertEquals(3, all.path("payments").size());
        JsonNode narrowed = get(payments(fuel, ""), token);
        assertEquals(whole, narrowed.path("category"));
        assertEquals(whole.at("/subcategories/0"), narrowed.path("subcategory"));
        assertEquals(List.of("2026-12-01 -900.0 HUF -900.0"), amounts(narrowed.path("payments")));
        assertEquals(0, get(payments(unused, ""), token).at("/subcategory/amount").asDouble());
        assertEquals(404, status(payments(fuel, ""), signUp()));
    }

    /** So that nothing is loaded for each transaction. */
    @Test
    void theCategoryOfASubcategoryComesWithTheTransaction() throws Exception {
        String token = signUp();
        long fuel = subcategory("Fuel", standard("TRANSPORT", token), token);
        saveWith(account("Everyday", "HUF", false), token, List.of(
                row("Card Payment", "2026-12-01 08:00:00", "Bean Petrol", "-900.00", "0.00", "HUF"),
                row("Transfer", "2026-12-02 08:00:00", "Transfer from Invented Person", "450.00", "0.00", "HUF")));
        categorise("Bean Petrol", fuel, token);
        List<BankAccount> chosen = List.of(accounts.findById(accountId("Everyday", token)).orElseThrow());
        LocalDateTime from = LocalDateTime.of(2026, 12, 1, 0, 0);
        List<BankTransaction> listed = transactions.findListed(chosen, false);
        assertEquals(204, put("/api/transactions/" + listed.get(0).getId() + "/paid-back-for",
                "{\"paymentId\":%d}".formatted(listed.get(1).getId()), token).statusCode());

        assertEquals(StandardCategory.TRANSPORT, listed.get(1).getCategory().whole().getStandard());
        assertEquals(StandardCategory.TRANSPORT, transactions.findCompletedBetween(chosen, from, from.plusDays(1)).get(0).getCategory().whole().getStandard());
        assertEquals(StandardCategory.TRANSPORT, transactions.findPaidBack(chosen.get(0).getUser()).get(0).getPaidBackFor().getCategory().whole().getStandard());
        // what was paid back lowers the subcategory and its category
        JsonNode whole = get(DECEMBER, token).at("/spending/0");
        assertEquals("450.0 0.0 450.0", whole.path("amount").asDouble() + " " + whole.path("own").asDouble() + " " + whole.at("/subcategories/0/amount").asDouble());
        assertEquals(2, get(payments(fuel, ""), token).path("payments").size());
    }
}
