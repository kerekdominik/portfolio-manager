package com.portfolio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.HoldingSnapshot;
import com.portfolio.entity.Category;
import com.portfolio.entity.CategoryRule;
import com.portfolio.entity.ConfirmedBalance;
import com.portfolio.entity.ManualSale;
import com.portfolio.entity.Pocket;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.TransferPair;
import com.portfolio.entity.User;
import com.portfolio.entity.asset.Stock;
import com.portfolio.entity.enums.Bank;
import com.portfolio.entity.enums.CategoryType;
import com.portfolio.entity.enums.StandardCategory;
import com.portfolio.entity.enums.RememberedBy;
import com.portfolio.entity.enums.Role;
import com.portfolio.entity.enums.TransactionKind;
import com.portfolio.repository.BankAccountRepository;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.HoldingSnapshotRepository;
import com.portfolio.repository.CategoryRepository;
import com.portfolio.repository.CategoryRuleRepository;
import com.portfolio.repository.ConfirmedBalanceRepository;
import com.portfolio.repository.ManualSaleRepository;
import com.portfolio.repository.PocketRepository;
import com.portfolio.repository.PortfolioRepository;
import com.portfolio.repository.StatementImportRepository;
import com.portfolio.repository.StockRepository;
import com.portfolio.repository.TransferPairRepository;
import com.portfolio.repository.UserRepository;
import com.portfolio.service.ExternalCryptoService;
import com.portfolio.service.ExternalStockService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The admin API over real HTTP: who gets in, and what each action does to the account. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "jwt.secret.key=dGVzdC1vbmx5LXNpZ25pbmcta2V5LXRlc3Qtb25seS1zaWduaW5nLWtleS10ZXN0LW9ubHktc2lnbmluZy1rZXktdGVzdC1vbmx5LXNpZ25pbmcta2V5LQ==",
        "spring.security.oauth2.client.registration.google.client-id=test",
        "spring.security.oauth2.client.registration.google.client-secret=test"
})
@ActiveProfiles("test")
class AdminApiTest {

    private static final String PASSWORD = "Secret123!";

    @LocalServerPort
    private int port;
    @Autowired
    private UserRepository users;
    @Autowired
    private HoldingSnapshotRepository snapshots;
    @Autowired
    private ManualSaleRepository sales;
    @Autowired
    private StockRepository stockRepository;
    @Autowired
    private PortfolioRepository portfolios;
    @Autowired
    private BankAccountRepository bankAccounts;
    @Autowired
    private PocketRepository pockets;
    @Autowired
    private ConfirmedBalanceRepository confirmedBalances;
    @Autowired
    private CategoryRepository categories;
    @Autowired
    private CategoryRuleRepository categoryRules;
    @Autowired
    private TransferPairRepository transferPairs;
    @Autowired
    private StatementImportRepository imports;
    @Autowired
    private BankTransactionRepository transactions;

    @MockitoBean
    private ExternalCryptoService cryptos;
    @MockitoBean
    private ExternalStockService stocks;

    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();

    private record Account(long id, String email, String token) {
    }

    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private Account signUp() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        String body = send("POST", "/api/auth/register", """
                {"username":"someone","email":"%s","password":"%s","firstName":"A","lastName":"B"}"""
                .formatted(email, PASSWORD), null).body();
        return new Account(users.findByEmail(email).orElseThrow().getId(), email, json.readTree(body).path("token").asText());
    }

    private Account signUpAdmin() throws Exception {
        Account account = signUp();
        User user = users.findById(account.id()).orElseThrow();
        user.setRole(Role.ADMIN);
        users.save(user);
        return account;
    }

    private HoldingSnapshot saveSnapshot(Account account) {
        long deletedHolding = account.id(); // any number does, no such holding has to exist
        HoldingSnapshot snapshot = new HoldingSnapshot(deletedHolding, LocalDate.of(2027, 1, 11));
        snapshot.setUser(users.findById(account.id()).orElseThrow());
        snapshot.setAsset(stockRepository.save(new Stock("AAPL", "Apple", "NASDAQ")));
        snapshot.setQuantity(BigDecimal.ONE);
        PortfolioAsset sold = new PortfolioAsset(deletedHolding, portfolios.findByUser(snapshot.getUser()).orElseThrow(),
                snapshot.getAsset(), null, 0, snapshot.getDay(), 100, 110, false);
        sales.save(new ManualSale(sold, snapshot.getDay(), BigDecimal.ONE, BigDecimal.TEN, "USD"));
        return snapshots.save(snapshot);
    }

    private BankTransaction saveTransaction(Account account) {
        BankAccount bankAccount = bankAccounts.save(
                new BankAccount(users.findById(account.id()).orElseThrow(), Bank.REVOLUT, "HUF", "Everyday", false));
        LocalDateTime time = LocalDateTime.of(2026, 12, 1, 8, 0);
        StatementImport statement = imports.save(new StatementImport(bankAccount, Instant.EPOCH, time.toLocalDate(), time.toLocalDate(), 1));
        confirmedBalances.save(new ConfirmedBalance(statement, time.toLocalDate(), true, BigDecimal.TEN));
        BankTransaction transaction = new BankTransaction(statement, "fingerprint");
        transaction.setKind(TransactionKind.TRANSFER);
        transaction.setStartedAt(time);
        transaction.setCompletedAt(time);
        transaction.setAmount(BigDecimal.TEN);
        transaction.setFee(BigDecimal.ZERO);
        transaction.setPocket(pockets.save(new Pocket(bankAccount, "Holiday")));
        Category category = categories.save(new Category(bankAccount.getUser(), "Pets", CategoryType.SPENDING, false));
        categoryRules.save(new CategoryRule(bankAccount.getUser(), RememberedBy.SHOP, "Shop", category));
        transaction.setCategory(category);
        BankTransaction saved = transactions.save(transaction);
        transferPairs.save(new TransferPair(saved, saved, false));
        return saved;
    }

    private void saveSubcategory(Category parent, User user) {
        Category subcategory = new Category(user, "Food", CategoryType.SPENDING, false);
        subcategory.setParent(parent);
        categories.save(subcategory);
    }

    private int login(String email, String password) throws Exception {
        return send("POST", "/api/auth/login",
                "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password), null).statusCode();
    }

    private JsonNode listed(Account admin, long id) throws Exception {
        for (JsonNode user : json.readTree(send("GET", "/api/admin/users", "", admin.token()).body())) {
            if (user.path("id").asLong() == id) {
                return user;
            }
        }
        return null;
    }

    @Test
    void onlyAnAdministratorGetsIn() throws Exception {
        Account user = signUp();

        assertEquals(401, send("GET", "/api/admin/users", "", null).statusCode());
        assertEquals(403, send("GET", "/api/admin/users", "", user.token()).statusCode());
        assertEquals(403, send("GET", "/api/admin/status", "", user.token()).statusCode());
        assertEquals(403, send("DELETE", "/api/admin/users/" + user.id(), "", user.token()).statusCode());
        assertEquals(200, send("GET", "/api/admin/status", "", signUpAdmin().token()).statusCode());
    }

    @Test
    void usersAreListedWithoutTheirPasswords() throws Exception {
        Account admin = signUpAdmin();
        Account user = signUp();

        JsonNode entry = listed(admin, user.id());

        assertEquals(user.email(), entry.path("email").asText());
        assertEquals("PASSWORD", entry.path("signIn").asText());
        assertEquals("USER", entry.path("role").asText());
        assertTrue(entry.path("enabled").asBoolean());
        assertEquals(0, entry.path("purchases").asInt());
        assertTrue(entry.path("password").isMissingNode());
    }

    @Test
    void aDisabledAccountIsShutOutAtOnce() throws Exception {
        Account admin = signUpAdmin();
        Account user = signUp();
        String path = "/api/admin/users/" + user.id() + "/enabled";

        assertEquals(204, send("PUT", path, "{\"enabled\":false}", admin.token()).statusCode());
        assertEquals(401, send("GET", "/api/watchlist", "", user.token()).statusCode());
        assertEquals(401, login(user.email(), PASSWORD));

        assertEquals(204, send("PUT", path, "{\"enabled\":true}", admin.token()).statusCode());
        assertEquals(200, login(user.email(), PASSWORD));
    }

    @Test
    void aNewPasswordReplacesTheOldOne() throws Exception {
        Account admin = signUpAdmin();
        Account user = signUp();

        HttpResponse<String> response = send("POST", "/api/admin/users/" + user.id() + "/password", "", admin.token());

        String password = json.readTree(response.body()).path("password").asText();
        assertEquals(16, password.length());
        assertEquals(401, login(user.email(), PASSWORD));
        assertEquals(200, login(user.email(), password));
    }

    @Test
    void aGoogleAccountGetsNoPassword() throws Exception {
        User google = new User();
        google.setEmail(UUID.randomUUID() + "@example.com");
        users.save(google);

        assertEquals(409, send("POST", "/api/admin/users/" + google.getId() + "/password", "",
                signUpAdmin().token()).statusCode());
    }

    @Test
    void deletingAnAccountRemovesItsData() throws Exception {
        Account admin = signUpAdmin();
        Account user = signUp();
        assertEquals(200, send("POST", "/api/groups", "{\"name\":\"Tech\"}", user.token()).statusCode());
        saveSnapshot(user);
        Category own = saveTransaction(user).getCategory();
        saveSubcategory(own, own.getUser());
        saveSubcategory(categories.findByStandard(StandardCategory.TRANSPORT).orElseThrow(), own.getUser());
        // moved into a category that was added later
        Category moved = categories.save(new Category(own.getUser(), "Moved", CategoryType.SPENDING, false));
        moved.setParent(categories.save(new Category(own.getUser(), "Later", CategoryType.SPENDING, false)));
        categories.save(moved);
        Account someoneElse = signUp();
        HoldingSnapshot ofSomeoneElse = saveSnapshot(someoneElse);
        BankTransaction transactionOfSomeoneElse = saveTransaction(someoneElse);

        assertEquals(204, send("DELETE", "/api/admin/users/" + user.id(), "", admin.token()).statusCode());

        assertTrue(users.findById(user.id()).isEmpty());
        assertEquals(List.of(ofSomeoneElse.getId()), snapshots.findAll().stream().map(HoldingSnapshot::getId).toList());
        assertEquals(List.of(someoneElse.id()), sales.findAll().stream().map(ManualSale::getHoldingId).toList());
        assertEquals(List.of(transactionOfSomeoneElse.getId()),
                transactions.findAll().stream().map(BankTransaction::getId).toList());
        assertEquals(1, bankAccounts.count());
        assertEquals(1, pockets.count());
        assertEquals(1, confirmedBalances.count());
        assertEquals(1, categoryRules.count());
        assertEquals(1, transferPairs.count());
        assertEquals(1, categories.findAll().stream().filter(category -> category.getUser() != null).count());
        assertEquals(1, imports.count());
        assertEquals(404, send("DELETE", "/api/admin/users/" + user.id(), "", admin.token()).statusCode());
    }

    @Test
    void administratorsCannotBeChangedHere() throws Exception {
        Account admin = signUpAdmin();

        assertEquals(409, send("DELETE", "/api/admin/users/" + admin.id(), "", admin.token()).statusCode());
        assertEquals(409, send("PUT", "/api/admin/users/" + admin.id() + "/enabled", "{\"enabled\":false}",
                admin.token()).statusCode());
        assertEquals(409, send("POST", "/api/admin/users/" + admin.id() + "/password", "", admin.token()).statusCode());
    }
}
