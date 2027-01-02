package com.portfolio;

import com.fasterxml.jackson.databind.JsonNode;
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

/** Categories and what is remembered about them. All statements here are invented. */
class CategoryApiTest extends StatementApiSupport {

    private static final String COFFEE_AGAIN =
            "Card Payment,Current,2026-12-08 08:00:00,2026-12-08 09:00:00,Bean Cafe,-75.00,0.00,HUF,COMPLETED,4000.00\n";
    private static final String TEA =
            "Card Payment,Current,2026-12-09 08:00:00,2026-12-09 09:00:00,Tea House,-100.00,0.00,HUF,COMPLETED,3900.00\n";
    private static final String PAID_BACK =
            "Transfer,Current,2026-12-10 08:00:00,2026-12-10 08:00:00,Transfer from Invented Person,2500.00,0.00,HUF,COMPLETED,6400.00\n";

    private HttpResponse<String> post(String body, String token) throws Exception {
        return send(to("/api/categories").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)), token);
    }

    private HttpResponse<String> delete(String path, String token) throws Exception {
        return send(to(path).DELETE(), token);
    }

    private long create(String name, String token) throws Exception {
        HttpResponse<String> response = post("{\"name\":\"%s\",\"type\":\"SPENDING\",\"fixed\":true}".formatted(name), token);
        assertEquals(201, response.statusCode(), response.body());
        return json.readTree(response.body()).path("id").asLong();
    }

    private long standard(String key, String token) throws Exception {
        return StreamSupport.stream(get("/api/categories", token).spliterator(), false)
                .filter(category -> category.path("standard").asText().equals(key)).findFirst().orElseThrow().path("id").asLong();
    }

    private JsonNode category(long id, String token) throws Exception {
        return StreamSupport.stream(get("/api/categories", token).spliterator(), false)
                .filter(category -> category.path("id").asLong() == id).findFirst().orElseThrow();
    }

    private JsonNode transactions(String token) throws Exception {
        return get("/api/transactions", token).path("transactions");
    }

    private HttpResponse<String> correct(JsonNode transaction, long category, boolean all, String token) throws Exception {
        return put("/api/transactions/" + transaction.path("id").asLong() + "/category",
                "{\"categoryId\":%d,\"all\":%b}".formatted(category, all), token);
    }

    private static List<Long> categories(JsonNode rows) {
        return StreamSupport.stream(rows.spliterator(), false)
                .map(row -> row.path("categoryId").isNull() ? null : row.path("categoryId").asLong()).toList();
    }

    @Test
    void everyUserHasTheDefaultCategories() throws Exception {
        JsonNode list = get("/api/categories", signUp());

        assertEquals(List.of("SALARY", "OTHER_INCOME", "HOUSING", "GROCERIES", "EATING_OUT", "TRANSPORT", "SHOPPING", "SUBSCRIPTIONS",
                "HEALTH", "OTHER", "JOINT_ACCOUNT", "INVESTING", "OWN_TRANSFER"), list.findValuesAsText("standard"));
        assertEquals("INCOME", list.get(0).path("type").asText());
        assertTrue(list.get(2).path("fixed").asBoolean());
        assertFalse(list.get(3).path("fixed").asBoolean());
        assertEquals("INVESTING", list.get(11).path("type").asText());
        assertEquals("TRANSFER", list.get(12).path("type").asText());
        assertTrue(list.get(0).path("name").isNull());
    }

    @Test
    void usersManageTheirOwnCategories() throws Exception {
        String token = signUp();
        long pets = create("  Pets ", token);

        assertEquals("Pets", category(pets, token).path("name").asText());
        assertTrue(category(pets, token).path("fixed").asBoolean());
        assertEquals(409, post("{\"name\":\"pets\",\"type\":\"SPENDING\"}", token).statusCode());
        assertEquals("Name is required", error(post("{\"name\":\" \",\"type\":\"SPENDING\"}", token)));
        assertEquals("Name is too long", error(post("{\"name\":\"" + "x".repeat(51) + "\",\"type\":\"SPENDING\"}", token)));
        assertEquals("Type is required", error(post("{\"name\":\"X\"}", token)));

        // only spending is fixed or flexible
        assertEquals(204, put("/api/categories/" + pets, "{\"name\":\"Gifts\",\"type\":\"INCOME\",\"fixed\":true}", token).statusCode());
        assertEquals("Gifts", category(pets, token).path("name").asText());
        assertEquals("INCOME", category(pets, token).path("type").asText());
        assertFalse(category(pets, token).path("fixed").asBoolean());

        String other = signUp();
        assertEquals(13, get("/api/categories", other).size());
        assertEquals(404, put("/api/categories/" + pets, "{\"name\":\"Mine\",\"type\":\"INCOME\"}", other).statusCode());
        assertEquals(404, delete("/api/categories/" + pets, other).statusCode());
        long salary = standard("SALARY", token);
        assertEquals(409, put("/api/categories/" + salary, "{\"name\":\"Mine\",\"type\":\"INCOME\"}", token).statusCode());
        assertEquals(409, delete("/api/categories/" + salary, token).statusCode());

        assertEquals(204, delete("/api/categories/" + pets, token).statusCode());
        assertEquals(13, get("/api/categories", token).size());
    }

    @Test
    void aCorrectionCanBeRememberedForTheShop() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + COFFEE + RENT + COFFEE_AGAIN, NEW_CURRENT, token);
        long eatingOut = standard("EATING_OUT", token);
        long groceries = standard("GROCERIES", token);
        JsonNode rows = transactions(token);
        assertEquals("SHOP", rows.get(0).path("rememberedBy").asText());
        assertEquals("PARTNER_SENT", rows.get(1).path("rememberedBy").asText());

        assertEquals(1, json.readTree(correct(rows.get(0), groceries, false, token).body()).path("changed").size());
        assertEquals(Arrays.asList(groceries, null, null), categories(transactions(token)));

        assertEquals(2, json.readTree(correct(rows.get(0), eatingOut, true, token).body()).path("changed").size());
        assertEquals(Arrays.asList(eatingOut, null, eatingOut), categories(transactions(token)));
        assertEquals(2, category(eatingOut, token).path("transactions").asInt());

        // the next statement
        String next = HEADER + TEA + COFFEE_AGAIN.replace("12-08", "12-11");
        JsonNode preview = part(preview(next, null, token), 0).path("rows");
        assertTrue(preview.get(0).path("categorisable").asBoolean());
        assertTrue(preview.get(0).path("categoryId").isNull());
        assertEquals(eatingOut, preview.get(1).path("categoryId").asLong());
        saveConfirmed(next, into(onlyAccount(token)), token);
        assertEquals(Arrays.asList(eatingOut, null), categories(transactions(token)).subList(0, 2));

        assertEquals(404, correct(rows.get(0), eatingOut, true, signUp()).statusCode());
        assertEquals(404, correct(rows.get(0), 999_999, true, token).statusCode());
        assertEquals(404, correct(rows.get(0), create("Theirs", signUp()), false, token).statusCode());
    }

    @Test
    void incomingMoneyOfAPartnerCanGetASpendingCategory(CapturedOutput output) throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + RENT + PAID_BACK, NEW_CURRENT, token);
        long eatingOut = standard("EATING_OUT", token);

        // what was sent to the same person can be for something else
        assertEquals(200, correct(transactions(token).get(0), eatingOut, true, token).statusCode());
        assertEquals(Arrays.asList(eatingOut, null), categories(transactions(token)));

        assertFalse(jdbc.queryForList("select * from category_rule").toString().contains("Invented"));
        assertFalse(output.getAll().contains("Invented Person"));
    }

    @Test
    void whatNamesNobodyIsRememberedByItsKind() throws Exception {
        String token = signUp();
        OtpFile file = new OtpFile()
                .row("3", "2026-12-05", "HAVI CSOMAGDÍJ", "Bank", "-100.0")
                .row("2", "2026-12-04", "KAMATJÓVÁÍRÁS", "Bank", "5.0")
                .row("1", "2026-12-03", "KP.FELVÉT/-BEFIZ. DÍJA", "Bank", "-50.0");
        assertEquals(200, upload("/api/statements", file.bytes(), """
                [{"currency":"HUF","newName":"Salary","balance":1}]""", token).statusCode());
        long other = standard("OTHER", token);

        assertEquals("KIND", transactions(token).get(0).path("rememberedBy").asText());
        correct(transactions(token).get(0), other, true, token);

        assertEquals(Arrays.asList(other, null, other), categories(transactions(token)));
    }

    @Test
    void categoriesCanBeChosenInThePreview() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + COFFEE, NEW_CURRENT, token);
        long account = onlyAccount(token);
        long eatingOut = standard("EATING_OUT", token);
        long health = standard("HEALTH", token);
        String file = HEADER + COFFEE + PENDING + COFFEE_AGAIN + TEA + COFFEE_AGAIN.replace("12-08", "12-12");

        JsonNode rows = part(preview(file, null, token), 0).path("rows");
        assertEquals(List.of("0", "1", "2", "3", "4"), rows.findValuesAsText("number"));
        assertEquals(List.of("false", "false", "true", "true", "true"), rows.findValuesAsText("categorisable"));
        assertEquals(rows.get(2).path("same").asInt(), rows.get(4).path("same").asInt());
        assertFalse(rows.get(2).path("same").equals(rows.get(3).path("same")));

        HttpResponse<String> saved = upload("/api/statements?confirmed=true", file, into(account), """
                [{"row":2,"categoryId":%d,"all":true},{"row":4,"categoryId":%d,"all":false}]""".formatted(eatingOut, health), token);
        assertEquals(200, saved.statusCode(), saved.body());
        assertEquals(Arrays.asList(health, null, eatingOut, eatingOut), categories(transactions(token)));

        String unknown = "[{\"row\":%d,\"categoryId\":%d}]";
        assertEquals(400, upload("/api/statements", HEADER + TEA.replace("12-09", "12-13"), into(account), unknown.formatted(7, health), token).statusCode());
        assertEquals(404, upload("/api/statements", HEADER + TEA.replace("12-09", "12-13"), into(account), unknown.formatted(0, 999_999), token).statusCode());
        assertEquals(4, transactions(token).size());
    }

    @Test
    void movesOfPocketsNeedNoCategory() throws Exception {
        String token = signUp();
        JsonNode sections = preview(WITH_POCKETS, null, token);
        assertEquals(List.of("true", "true", "false", "false"), part(sections, 0).findValuesAsText("categorisable"));
        assertEquals(List.of("false", "false", "true"), part(sections, 1).findValuesAsText("categorisable"));
        save(WITH_POCKETS, NEW_CURRENT, token);

        JsonNode listed = transactions(token);
        assertEquals("FROM_POCKET", listed.get(1).path("move").asText());
        assertTrue(listed.get(1).path("rememberedBy").isNull());
        assertEquals("Money moved to or from a pocket has no category",
                error(correct(listed.get(1), standard("OTHER", token), false, token)));
        // from a friend, the rent and the coffee
        assertEquals(3, get("/api/transactions?withoutCategory=true", token).path("transactions").size());
        correct(listed.get(0), standard("OTHER", token), false, token);
        assertEquals(2, get("/api/transactions?withoutCategory=true", token).path("transactions").size());
    }

    @Test
    void deletingACategoryInUseNeedsAnotherOne() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + COFFEE + COFFEE_AGAIN, NEW_CURRENT, token);
        long pets = create("Pets", token);
        correct(transactions(token).get(0), pets, true, token);

        assertEquals(409, delete("/api/categories/" + pets, token).statusCode());
        assertEquals(409, delete("/api/categories/" + pets + "?moveTo=" + pets, token).statusCode());
        assertEquals(404, delete("/api/categories/" + pets + "?moveTo=" + create("Theirs", signUp()), token).statusCode());
        long groceries = standard("GROCERIES", token);
        assertEquals(204, delete("/api/categories/" + pets + "?moveTo=" + groceries, token).statusCode());

        assertEquals(List.of(groceries, groceries), categories(transactions(token)));
        // what was remembered goes there as well
        assertEquals(groceries, part(preview(HEADER + COFFEE_AGAIN.replace("12-08", "12-12"), null, token), 0)
                .path("rows").get(0).path("categoryId").asLong());
    }

    @Test
    void aCategoryThatIsOnlyRememberedCanBeDeleted() throws Exception {
        String token = signUp();
        save(HEADER + COFFEE, NEW_CURRENT, token);
        long pets = create("Pets", token);
        correct(transactions(token).get(0), pets, true, token);
        delete("/api/statements/" + get("/api/statements", token).get(0).path("id").asLong(), token);

        assertEquals(204, delete("/api/categories/" + pets, token).statusCode());
        assertTrue(part(preview(HEADER + COFFEE, null, token), 0).path("rows").get(0).path("categoryId").isNull());
    }

    @Test
    void aSavedRowInAFileChangesNoCategory() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + COFFEE, NEW_CURRENT, token);
        long other = standard("OTHER", token);

        HttpResponse<String> again = upload("/api/statements?confirmed=true", HEADER + COFFEE, into(onlyAccount(token)),
                "[{\"row\":0,\"categoryId\":%d,\"all\":true}]".formatted(other), token);

        assertEquals(200, again.statusCode(), again.body());
        assertTrue(transactions(token).get(0).path("categoryId").isNull());
        assertEquals(0, category(other, token).path("transactions").asInt());
    }

    @Test
    void aMoveLosesItsCategoryWhenItsOtherSideArrivesLater() throws Exception {
        String token = signUp();
        String inCurrent = "Transfer,Current,2026-12-11 08:00:00,2026-12-11 08:00:00,To pocket HUF Holiday from HUF,-500.00,0.00,HUF,COMPLETED,8600.00\n";
        String inPocket = "Transfer,Savings,2026-12-11 08:00:00,2026-12-11 08:00:00,To pocket HUF Holiday from HUF,500.00,0.00,HUF,COMPLETED,500.00\n";
        saveConfirmed(HEADER + inCurrent, NEW_CURRENT, token);
        long other = standard("OTHER", token);
        assertEquals(200, correct(transactions(token).get(0), other, false, token).statusCode());

        saveConfirmed(HEADER + inPocket, into(onlyAccount(token)), token);

        assertEquals(1, transactions(token).size());
        assertTrue(transactions(token).get(0).path("categoryId").isNull());
        assertEquals(0, category(other, token).path("transactions").asInt());
    }

    /** @param parent null for a category of its own */
    private static String category(String name, String type, boolean fixed, Long parent) {
        return "{\"name\":\"%s\",\"type\":\"%s\",\"fixed\":%b,\"parentId\":%d}".formatted(name, type, fixed, parent);
    }

    private long createIn(long parent, String name, String token) throws Exception {
        HttpResponse<String> response = post(category(name, "SPENDING", false, parent), token);
        assertEquals(201, response.statusCode(), response.body());
        assertEquals(parent, json.readTree(response.body()).path("parentId").asLong());
        return json.readTree(response.body()).path("id").asLong();
    }

    private HttpResponse<String> change(long id, String body, String token) throws Exception {
        return put("/api/categories/" + id, body, token);
    }

    private void assertRefused(String reason, HttpResponse<String> response) throws Exception {
        assertEquals(409, response.statusCode(), response.body());
        assertEquals(reason, json.readTree(response.body()).path("error").asText());
    }

    private static String line(JsonNode category) {
        return (category.path("name").isNull() ? category.path("standard").asText() : category.path("name").asText())
                + " " + category.path("type").asText() + " " + category.path("fixed").asBoolean();
    }

    @Test
    void subcategoriesFollowTheirCategoryInTheList() throws Exception {
        String token = signUp();
        long transport = standard("TRANSPORT", token);
        long car = create("Car", token);
        create("Zoo", token);
        createIn(car, "service", token);
        createIn(car, "Fuel", token);
        createIn(transport, "Fuel", token);
        create("Fuel", token);

        JsonNode list = get("/api/categories", token);

        assertEquals(List.of("TRANSPORT SPENDING false", "Fuel SPENDING false", "SHOPPING SPENDING false"),
                StreamSupport.stream(list.spliterator(), false).map(CategoryApiTest::line).toList().subList(5, 8));
        assertEquals(transport, list.get(6).path("parentId").asLong());
        assertTrue(list.get(5).path("parentId").isNull());
        assertEquals(List.of("Car SPENDING true", "Fuel SPENDING false", "service SPENDING false", "Fuel SPENDING true", "Zoo SPENDING true"),
                StreamSupport.stream(list.spliterator(), false).map(CategoryApiTest::line).toList().subList(14, 19));
        // those in a default category are of their user only
        assertEquals(13, get("/api/categories", signUp()).size());
    }

    @Test
    void aSubcategoryGoesOnlyWhereItFits() throws Exception {
        String token = signUp();
        long car = create("Car", token);
        long fuel = createIn(car, "Fuel", token);
        long travel = create("Travel", token);
        createIn(travel, "fuel", token);
        create("Service", token);
        long foreign = create("Theirs", signUp());

        assertRefused("A subcategory cannot have subcategories", post(category("Diesel", "SPENDING", false, fuel), token));
        assertRefused("A subcategory has the type of its category", post(category("Refunds", "INCOME", false, car), token));
        assertRefused("The category already has a subcategory with this name", post(category(" FUEL ", "SPENDING", false, car), token));
        assertEquals(404, post(category("X", "SPENDING", false, foreign), token).statusCode());
        assertEquals(404, post(category("X", "SPENDING", false, 999_999L), token).statusCode());

        assertRefused("A category cannot be in itself", change(car, category("Car", "SPENDING", true, car), token));
        assertRefused("A category with subcategories cannot be in another one", change(car, category("Car", "SPENDING", true, travel), token));
        assertRefused("A subcategory has the type of its category", change(fuel, category("Fuel", "INCOME", false, car), token));
        assertRefused("The category already has a subcategory with this name", change(fuel, category("Fuel", "SPENDING", false, travel), token));
        assertRefused("You already have a category with this name", change(fuel, category("Service", "SPENDING", false, null), token));
        assertEquals(404, change(fuel, category("Fuel", "SPENDING", false, foreign), token).statusCode());
        assertEquals(car, category(fuel, token).path("parentId").asLong());
    }

    @Test
    void subcategoriesOfSomeoneElseCannotBeUsed() throws Exception {
        String token = signUp();
        long fuel = createIn(standard("TRANSPORT", token), "Fuel", token);
        String stranger = signUp();
        saveConfirmed(HEADER + COFFEE, NEW_CURRENT, stranger);
        long pets = create("Pets", stranger);

        assertEquals(404, change(fuel, category("Mine", "SPENDING", false, null), stranger).statusCode());
        assertEquals(404, delete("/api/categories/" + fuel, stranger).statusCode());
        assertEquals(404, post(category("X", "SPENDING", false, fuel), stranger).statusCode());
        assertEquals(404, correct(transactions(stranger).get(0), fuel, true, stranger).statusCode());
        assertEquals(404, delete("/api/categories/" + pets + "?moveTo=" + fuel, stranger).statusCode());
        // the name is free for them too
        createIn(standard("TRANSPORT", stranger), "Fuel", stranger);
    }

    @Test
    void aCategoryMovesInAndOutWithItsTransactionsAndWhatIsRemembered() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + COFFEE + COFFEE_AGAIN, NEW_CURRENT, token);
        long coffee = create("Coffee", token);
        long eatingOut = standard("EATING_OUT", token);
        correct(transactions(token).get(0), coffee, true, token);

        assertEquals(204, change(coffee, category("Coffee", "SPENDING", false, eatingOut), token).statusCode());

        assertEquals(eatingOut, category(coffee, token).path("parentId").asLong());
        assertEquals(2, category(coffee, token).path("transactions").asInt());
        assertEquals(0, category(eatingOut, token).path("transactions").asInt());
        assertEquals(List.of(coffee, coffee), categories(transactions(token)));
        assertEquals(coffee, get("/api/remembered-categories", token).get(0).path("categoryId").asLong());

        // left out is a category of its own too
        assertEquals(204, change(coffee, "{\"name\":\"Coffee\",\"type\":\"SPENDING\"}", token).statusCode());

        assertTrue(category(coffee, token).path("parentId").isNull());
        assertEquals(List.of(coffee, coffee), categories(transactions(token)));
        assertEquals(coffee, get("/api/remembered-categories", token).get(0).path("categoryId").asLong());
    }

    @Test
    void aShopIsRememberedForASubcategory() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + COFFEE, NEW_CURRENT, token);
        long coffee = createIn(standard("EATING_OUT", token), "Coffee", token);
        assertEquals(200, correct(transactions(token).get(0), coffee, true, token).statusCode());

        assertEquals(coffee, part(preview(HEADER + COFFEE_AGAIN, null, token), 0).path("rows").get(0).path("categoryId").asLong());
        saveConfirmed(HEADER + COFFEE_AGAIN, into(onlyAccount(token)), token);

        assertEquals(List.of(coffee, coffee), categories(transactions(token)));
    }

    @Test
    void subcategoriesFollowTheTypeOfTheirCategory() throws Exception {
        String token = signUp();
        long car = create("Car", token);
        HttpResponse<String> tax = post(category("Tax", "SPENDING", true, car), token);
        long taxId = json.readTree(tax.body()).path("id").asLong();

        assertEquals(204, change(car, category("Car", "SPENDING", false, null), token).statusCode());
        assertEquals("Tax SPENDING true", line(category(taxId, token)));

        assertEquals(204, change(car, category("Car", "INCOME", false, null), token).statusCode());
        assertEquals("Tax INCOME false", line(category(taxId, token)));
    }

    @Test
    void aCategoryIsDeletedOnlyWithoutSubcategories() throws Exception {
        String token = signUp();
        saveConfirmed(HEADER + COFFEE + TEA, NEW_CURRENT, token);
        long car = create("Car", token);
        long fuel = createIn(car, "Fuel", token);
        long groceries = standard("GROCERIES", token);
        correct(transactions(token).get(0), fuel, true, token);

        String reason = "This category has subcategories. Move or delete them first";
        assertRefused(reason, delete("/api/categories/" + car, token));
        assertRefused(reason, delete("/api/categories/" + car + "?moveTo=" + groceries, token));
        assertEquals(409, delete("/api/categories/" + fuel, token).statusCode());
        assertEquals(409, delete("/api/categories/" + fuel + "?moveTo=" + fuel, token).statusCode());

        assertEquals(204, delete("/api/categories/" + fuel + "?moveTo=" + car, token).statusCode());
        assertEquals(Arrays.asList(car, null), categories(transactions(token)));
        assertEquals(car, get("/api/remembered-categories", token).get(0).path("categoryId").asLong());

        // the other way round a subcategory can be chosen for the transactions of a category
        long snacks = createIn(groceries, "Snacks", token);
        assertEquals(204, delete("/api/categories/" + car + "?moveTo=" + snacks, token).statusCode());
        assertEquals(Arrays.asList(snacks, null), categories(transactions(token)));
    }
}
