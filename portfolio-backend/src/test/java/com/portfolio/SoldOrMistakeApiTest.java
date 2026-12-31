package com.portfolio;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.portfolio.dto.external.api.stock.StockQuote;
import com.portfolio.entity.HoldingSnapshot;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.User;
import com.portfolio.entity.asset.Crypto;
import com.portfolio.entity.asset.Stock;
import com.portfolio.repository.CryptoRepository;
import com.portfolio.repository.HoldingSnapshotRepository;
import com.portfolio.repository.PortfolioAssetRepository;
import com.portfolio.repository.PortfolioRepository;
import com.portfolio.repository.StockRepository;
import com.portfolio.repository.UserRepository;
import com.portfolio.service.ExternalCryptoService;
import com.portfolio.service.ExternalStockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/** What happens to a holding, its sales and its saved days when less or more of it is entered, over real HTTP. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:sales",
        "jwt.secret.key=dGVzdC1vbmx5LXNpZ25pbmcta2V5LXRlc3Qtb25seS1zaWduaW5nLWtleS10ZXN0LW9ubHktc2lnbmluZy1rZXktdGVzdC1vbmx5LXNpZ25pbmcta2V5LQ==",
        "spring.security.oauth2.client.registration.google.client-id=test",
        "spring.security.oauth2.client.registration.google.client-secret=test"
})
@ActiveProfiles("test")
class SoldOrMistakeApiTest {

    private static final LocalDate BOUGHT = LocalDate.of(2026, 1, 1);
    private static final String NOT_SAID = "The saved quantity is another one. "
            + "Reload the page, or say whether the difference was sold or entered by mistake";
    private static final String CHANGED = "The quantity has changed in the meantime. Reload the page and try again";

    @LocalServerPort
    private int port;
    @Autowired
    private UserRepository users;
    @Autowired
    private PortfolioRepository portfolios;
    @Autowired
    private PortfolioAssetRepository holdings;
    @Autowired
    private HoldingSnapshotRepository savedDays;
    @Autowired
    private StockRepository stockRepository;
    @Autowired
    private CryptoRepository cryptoRepository;
    @Autowired
    private JdbcTemplate jdbc;

    // keep the price lookups off the network
    @MockitoBean
    private ExternalCryptoService cryptos;
    @MockitoBean
    private ExternalStockService stocks;

    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();

    private String token;
    private PortfolioAsset apples;

    @BeforeEach
    void tenApplesWithFourSavedDays() throws Exception {
        token = signUp();
        User user = users.findAll().stream().max(Comparator.comparing(User::getId)).orElseThrow();
        apples = holdings.save(new PortfolioAsset(null, portfolios.findByUser(user).orElseThrow(),
                stockRepository.save(new Stock("AAPL", "Apple", "NASDAQ")), null, 10, BOUGHT, 100, 110));
        for (int day = 1; day <= 4; day++) {
            saveDay(user, apples, LocalDate.of(2026, 1, day));
        }
    }

    private void saveDay(User user, PortfolioAsset holding, LocalDate day) {
        HoldingSnapshot saved = new HoldingSnapshot(holding.getId(), day);
        saved.setUser(user);
        saved.setAsset(holding.getAsset());
        saved.setQuantity(BigDecimal.valueOf(holding.getQuantity()));
        saved.setPrice(BigDecimal.valueOf(100L + day.getDayOfMonth()));
        saved.setPriceCurrency("USD");
        savedDays.save(saved);
    }

    private HttpRequest request(String method, String path, String body, String user) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (user != null) {
            request.header("Authorization", "Bearer " + user);
        }
        return request.build();
    }

    private HttpResponse<String> send(String method, String path, String body, String user) throws Exception {
        return client.send(request(method, path, body, user), HttpResponse.BodyHandlers.ofString());
    }

    private String signUp() throws Exception {
        return json.readTree(send("POST", "/api/auth/register", """
                {"username":"someone","email":"%s@example.com","password":"Secret123!","firstName":"A","lastName":"B"}"""
                .formatted(UUID.randomUUID()), null).body()).path("token").asText();
    }

    private String path() {
        return "/api/stock/" + apples.getId();
    }

    private static String edited(double quantity, String change) {
        return edited(quantity, BOUGHT, change);
    }

    private static String edited(double quantity, LocalDate purchaseDate, String change) {
        return "{\"price\":100,\"quantity\":%s,\"purchaseDate\":\"%s\",\"groupId\":\"\",\"change\":%s}"
                .formatted(quantity, purchaseDate, change);
    }

    private static String sold(double previous, int day, double price) {
        return "{\"reason\":\"SOLD\",\"previousQuantity\":%s,\"date\":\"2026-01-0%d\",\"price\":%s}".formatted(previous, day, price);
    }

    private static String mistake(double previous) {
        return "{\"reason\":\"MISTAKE\",\"previousQuantity\":%s}".formatted(previous);
    }

    private void assertDone(HttpResponse<String> response) {
        assertEquals(200, response.statusCode(), response.body());
    }

    private void assertRefused(int status, String reason, HttpResponse<String> response) throws Exception {
        assertEquals(status, response.statusCode(), response.body());
        assertEquals(reason, json.readTree(response.body()).path("error").asText());
    }

    private double held() {
        return holdings.findById(apples.getId()).orElseThrow().getQuantity();
    }

    private void assertSavedDays(double... quantities) {
        List<HoldingSnapshot> days = savedDays.findAll().stream()
                .filter(day -> day.getHoldingId().equals(apples.getId()))
                .sorted(Comparator.comparing(HoldingSnapshot::getDay)).toList();
        assertEquals(Arrays.stream(quantities).boxed().toList(),
                days.stream().map(day -> day.getQuantity().doubleValue()).toList());
        assertEquals(List.of(101.0, 102.0, 103.0, 104.0), days.stream().map(day -> day.getPrice().doubleValue()).toList(),
                "saved prices never change");
    }

    private List<Map<String, Object>> sales() {
        return jdbc.queryForList("select * from manual_sale where holding_id = ? order by sale_day", apples.getId());
    }

    @Test
    void loweringAQuantityWithoutSayingWhyIsRefused() throws Exception {
        assertRefused(409, NOT_SAID, send("PUT", path(), edited(7, null), token));

        assertEquals(10, held());
        assertSavedDays(10, 10, 10, 10);
    }

    @Test
    void deletingWithoutSayingWhyIsRefused() throws Exception {
        assertRefused(409, "Say whether the holding was sold or entered by mistake", send("DELETE", path(), "", token));

        assertEquals(10, held());
    }

    @Test
    void aSaleInThePastLowersTheSavedDaysFromItsDateOn() throws Exception {
        assertDone(send("PUT", path(), edited(7, sold(10, 3, 120.5)), token));

        assertEquals(7, held());
        assertSavedDays(10, 10, 7, 7);
        Map<String, Object> sale = sales().get(0);
        assertEquals("2026-01-03", sale.get("sale_day").toString());
        assertEquals(3, ((BigDecimal) sale.get("quantity")).doubleValue());
        assertEquals(120.5, ((BigDecimal) sale.get("price")).doubleValue());
        assertEquals("USD", sale.get("price_currency"));
        assertEquals(100, ((BigDecimal) sale.get("purchase_price")).doubleValue());
        assertEquals(BOUGHT.toString(), sale.get("purchase_date").toString());
        assertEquals(apples.getAsset().getId(), sale.get("asset_id"));
        assertEquals(apples.getPortfolio().getUser().getId(), sale.get("user_id"));
    }

    @Test
    void aHoldingSoldCompletelyLeavesTheListButItsSaleAndSavedDaysStay() throws Exception {
        assertDone(send("DELETE", path(), sold(10, 3, 0), token));

        assertEquals("[]", send("GET", "/api/stock", "", token).body());
        assertSavedDays(10, 10, 0, 0);
        assertEquals(10, ((BigDecimal) sales().get(0).get("quantity")).doubleValue());
    }

    @Test
    void aMistakeCorrectsTheSavedDaysToo() throws Exception {
        assertDone(send("PUT", path(), edited(7, mistake(10)), token));

        assertEquals(7, held());
        assertSavedDays(7, 7, 7, 7);
        assertTrue(sales().isEmpty());
    }

    @Test
    void raisingAWrongQuantityCorrectsTheSavedDaysToo() throws Exception {
        assertDone(send("PUT", path(), edited(12.5, mistake(10)), token));

        assertEquals(12.5, held());
        assertSavedDays(12.5, 12.5, 12.5, 12.5);
    }

    /** Days before the purchase are only saved if its date was edited, so they were just as wrong. */
    @Test
    void aMistakeIsCorrectedOnEverySavedDayAlsoBeforeALaterPurchaseDate() throws Exception {
        assertDone(send("PUT", path(), edited(7, LocalDate.of(2026, 1, 3), mistake(10)), token));

        assertSavedDays(7, 7, 7, 7);
    }

    @Test
    void aHoldingEnteredByMistakeWasNeverOwned() throws Exception {
        // a later purchase date does not leave the days before it as a false peak
        assertDone(send("PUT", path(), edited(10, LocalDate.of(2026, 1, 3), null), token));

        assertDone(send("DELETE", path(), mistake(10), token));

        assertEquals("[]", send("GET", "/api/stock", "", token).body());
        assertSavedDays(0, 0, 0, 0);
        assertTrue(sales().isEmpty());
    }

    @Test
    void salesAreRecordedInAnyOrder() throws Exception {
        assertDone(send("PUT", path(), edited(7, sold(10, 4, 120)), token));
        assertDone(send("PUT", path(), edited(2, sold(7, 2, 120)), token));

        assertSavedDays(10, 5, 5, 2);
    }

    /** Ten were held on that day, but three of them were still there to be sold later. */
    @Test
    void noMoreCanBeSoldThanWasHeldLessWhatWasSoldLater() throws Exception {
        assertDone(send("PUT", path(), edited(7, sold(10, 4, 120)), token));

        assertRefused(409, CHANGED, send("DELETE", path(), sold(10, 2, 120), token));
        assertRefused(400, "Quantity must be more than 0", send("PUT", path(), edited(-3, sold(7, 2, 120)), token));

        assertEquals(7, held());
        assertSavedDays(10, 10, 10, 7);
    }

    @Test
    void nothingCanBeSoldBeforeThePurchase() throws Exception {
        assertRefused(409, "The sale cannot be before the purchase",
                send("PUT", path(), edited(7, LocalDate.of(2026, 1, 3), sold(10, 2, 120)), token));

        assertEquals(10, held());
        assertEquals(BOUGHT, holdings.findById(apples.getId()).orElseThrow().getPurchaseDate());
        assertTrue(sales().isEmpty());
    }

    @Test
    void thePurchaseCannotBeMovedAfterASale() throws Exception {
        assertDone(send("PUT", path(), edited(7, sold(10, 2, 120)), token));

        assertRefused(409, "The purchase cannot be after a sale of the holding",
                send("PUT", path(), edited(7, LocalDate.of(2026, 1, 3), null), token));
        assertDone(send("PUT", path(), edited(7, LocalDate.of(2026, 1, 2), null), token));
    }

    @Test
    void aMistakeAfterASaleLeavesTheSalePossible() throws Exception {
        assertDone(send("PUT", path(), edited(7, sold(10, 3, 120)), token));

        assertDone(send("PUT", path(), edited(1, mistake(7)), token));
        assertSavedDays(4, 4, 1, 1);

        // what was sold was owned, only the rest was never there
        assertDone(send("DELETE", path(), mistake(1), token));
        assertSavedDays(3, 3, 0, 0);
        assertEquals(1, sales().size());
    }

    @Test
    void aFormOpenedBeforeAnotherChangeDoesNotUndoIt() throws Exception {
        assertDone(send("PUT", path(), edited(7, sold(10, 3, 120)), token));

        assertRefused(409, NOT_SAID, send("PUT", path(), edited(10, null), token));
        assertRefused(409, CHANGED, send("PUT", path(), edited(12, mistake(10)), token));
        // the same request again, such as after a lost answer
        assertRefused(409, CHANGED, send("PUT", path(), edited(7, sold(10, 3, 120)), token));

        assertEquals(7, held());
        assertEquals(1, sales().size());
    }

    @Test
    void aSaleHasToLowerTheQuantity() throws Exception {
        assertRefused(409, "A sale has to lower the quantity", send("PUT", path(), edited(12, sold(10, 3, 120)), token));
        assertRefused(409, "A sale has to lower the quantity", send("PUT", path(), edited(10, sold(10, 3, 120)), token));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"previousQuantity":10}                                                       | Say whether the holding was sold or entered by mistake
            {"reason":"MISTAKE"}                                                          | Previous quantity is required
            {"reason":"SOLD","previousQuantity":10,"price":1}                             | Sale date is required
            {"reason":"SOLD","previousQuantity":10,"date":"2026-01-03"}                   | Price is required
            {"reason":"SOLD","previousQuantity":10,"date":"2999-01-03","price":1}         | Sale date cannot be in the future
            {"reason":"SOLD","previousQuantity":10,"date":"2026-01-03","price":-1}        | Price cannot be negative
            {"reason":"SOLD","previousQuantity":10,"date":"2026-01-03","price":1e30}      | Price is too large
            {"reason":"MISTAKE","previousQuantity":"NaN"}                                 | Previous quantity is not valid
            {"reason":"MISTAKE","previousQuantity":1e999}                                 | Previous quantity is not valid
            {"reason":"MISTAKE","previousQuantity":-10}                                   | Previous quantity is not valid
            {"reason":"SOLD","previousQuantity":10,"date":"2026-01-03","price":"NaN"}     | Price cannot be negative. Price is too large
            {"reason":"SOLD","previousQuantity":10,"date":"2026-01-03","price":1e999}     | Price is too large
            {"reason":"LOST","previousQuantity":10}                                       | Failed to read request
            """)
    void anIncompleteAnswerIsRefusedWithAReason(String change, String reason) throws Exception {
        assertRefused(400, reason, send("PUT", path(), edited(7, change), token));
        assertRefused(400, reason, send("DELETE", path(), change, token));
        assertEquals(10, held());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            "NaN" | 7     | Price cannot be negative. Price is too large
            1e999 | 7     | Price is too large
            1e20  | 7     | Price is too large
            100   | "NaN" | Quantity is too large. Quantity must be more than 0
            100   | 1e999 | Quantity is too large
            """, quoteCharacter = '`')
    void whatIsNoAmountIsRefusedWithAReason(String price, String quantity, String reason) throws Exception {
        String purchase = "{\"price\":%s,\"quantity\":%s,\"change\":%s}".formatted(price, quantity, mistake(10));

        assertRefused(400, reason, send("PUT", path(), purchase, token));
        assertRefused(400, reason, send("POST", "/api/stock", purchase, token));
        assertRefused(400, reason, send("POST", "/api/crypto", purchase, token));
    }

    @Test
    void aCoinIsSoldInTheSameWay() throws Exception {
        Crypto bitcoin = cryptoRepository.save(new Crypto("bitcoin", "Bitcoin", "btc"));
        PortfolioAsset coins = holdings.save(new PortfolioAsset(null, apples.getPortfolio(), bitcoin, null, 0.3, BOUGHT, 100, 110));
        String coin = "/api/crypto/" + coins.getId();

        assertRefused(409, NOT_SAID, send("PUT", coin, edited(0.1, null), token));
        assertDone(send("PUT", coin, edited(0.1, sold(0.3, 3, 120)), token));
        assertDone(send("DELETE", coin, sold(0.1, 3, 120), token));

        List<BigDecimal> sold = jdbc.queryForList(
                "select quantity from manual_sale where holding_id = ? order by id", BigDecimal.class, coins.getId());
        assertEquals(List.of("0.2", "0.1"), sold.stream().map(quantity -> quantity.stripTrailingZeros().toPlainString()).toList());
    }

    @Test
    void theHoldingOfSomeoneElseIsNotFound() throws Exception {
        String someoneElse = signUp();

        assertRefused(404, "Holding not found", send("PUT", path(), edited(7, mistake(10)), someoneElse));
        assertRefused(404, "Holding not found", send("DELETE", path(), mistake(10), someoneElse));
        assertEquals(401, send("DELETE", path(), mistake(10), null).statusCode());
        assertEquals(10, held());
    }

    /** Every screen with holdings saves their new prices, after a lookup that can take seconds. */
    @Test
    void aSaleWhileThePricesAreLookedUpIsNotUndone() throws Exception {
        apples.setAsset(stockRepository.save(new Stock("SLOW", "Slow", "NASDAQ")));
        holdings.save(apples);
        when(stocks.isConfigured()).thenReturn(true);
        when(stocks.getCurrentStockPriceInUSD("SLOW")).thenAnswer(lookup -> {
            assertDone(send("PUT", path(), edited(7, sold(10, 3, 120)), token));
            return new StockQuote(130, BOUGHT);
        });

        assertDone(send("GET", "/api/stock", "", token));

        PortfolioAsset saved = holdings.findById(apples.getId()).orElseThrow();
        assertEquals(130, saved.getCurrentPrice());
        assertEquals(7, saved.getQuantity());
    }

    @Test
    void twoSalesAtOnceDoNotSellMoreThanThereIs() throws Exception {
        List<CompletableFuture<HttpResponse<String>>> requests = Stream.generate(
                        () -> request("PUT", path(), edited(4, sold(10, 3, 120)), token))
                .limit(6).map(sale -> client.sendAsync(sale, HttpResponse.BodyHandlers.ofString())).toList();

        List<Integer> answers = requests.stream().map(answer -> answer.join().statusCode()).sorted().toList();

        assertEquals(List.of(200, 409, 409, 409, 409, 409), answers);
        assertEquals(4, held());
        assertEquals(1, sales().size());
        assertSavedDays(10, 10, 4, 4);
    }
}
