package com.portfolio;

import com.portfolio.entity.Category;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.CategoryType;
import com.portfolio.entity.enums.StandardCategory;
import com.portfolio.repository.CategoryRepository;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Applies the Flyway migrations to a real PostgreSQL and lets Hibernate validate the result against the entities.
 * If an entity changes without a matching migration, the application context fails to start and this test fails.
 * Skipped when Docker is not available.
 */
@DataJpaTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class DatabaseMigrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private TestEntityManager entities;
    @Autowired
    private CategoryRepository categories;

    @Test
    void migrationsApplyCleanlyAndMatchTheEntities() {
        // reaching this point means Flyway ran and Hibernate's schema validation passed
        List<String> failedMigrations = jdbcTemplate.queryForList(
                "select version from flyway_schema_history where success = false", String.class);
        assertTrue(failedMigrations.isEmpty(), "failed migrations: " + failedMigrations);

        Integer applied = jdbcTemplate.queryForObject(
                "select count(*) from flyway_schema_history where success = true", Integer.class);
        assertTrue(applied != null && applied >= 1, "expected at least the baseline migration");
    }

    @Test
    void baselineCreatesTheApplicationTables() {
        List<String> tables = jdbcTemplate.queryForList(
                "select table_name from information_schema.tables where table_schema = 'public'", String.class);

        for (String expected : List.of("users", "group", "portfolio", "portfolio_asset", "common_asset",
                "stock", "cryptocurrency", "stock_list", "crypto_list",
                "watchlist_item", "asset_price", "holding_snapshot", "exchange_rate",
                "bank_account", "statement_import", "bank_transaction", "pocket", "confirmed_balance", "category", "category_rule", "transfer_pair", "manual_sale")) {
            assertTrue(tables.contains(expected), "missing table " + expected + ", found " + tables);
        }
        assertEquals(1, jdbcTemplate.queryForObject(
                "select count(*) from information_schema.sequences where sequence_name = 'users_seq'", Integer.class));
    }

    @Test
    void aSaleOutlivesItsHoldingButNotItsAsset() {
        assertEquals(List.of("fk_manual_sale_asset", "fk_manual_sale_user"), jdbcTemplate.queryForList("""
                select constraint_name from information_schema.table_constraints
                where table_name = 'manual_sale' and constraint_type = 'FOREIGN KEY' order by constraint_name""", String.class));
    }

    /** The other tests look at all schemas. */
    @AfterEach
    void dropTheOlderSchema() {
        jdbcTemplate.execute("drop schema if exists older cascade");
    }

    /** Without a transaction, whose locks the migration would wait for. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void whatWasRememberedForAPartnerCountsForMoneySentAndReceived() {
        migrate("13");
        jdbcTemplate.update("""
                insert into older.users (id, username, email, password, first_name, last_name) values (1, 'a', 'a@example.com', 'x', 'A', 'B')""");
        jdbcTemplate.update("insert into older.category (id, name, type, fixed, user_id) values (1000, 'Rent', 'SPENDING', true, 1)");
        jdbcTemplate.update("""
                insert into older.category_rule (user_id, remembered_by, remembered_value, category_id)
                values (1, 'PARTNER', 'hash', 1000), (1, 'SHOP', 'Bean Cafe', 1000)""");

        migrate("14");

        assertEquals(List.of("PARTNER_RECEIVED hash 1000", "PARTNER_SENT hash 1000", "SHOP Bean Cafe 1000"), jdbcTemplate.queryForList("""
                select remembered_by || ' ' || remembered_value || ' ' || category_id from older.category_rule order by remembered_by""", String.class));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void whatWasPaidInBeforeIsNotMarkedAsPaidByTheUser() {
        migrate("15");
        jdbcTemplate.update("""
                insert into older.users (id, username, email, password, first_name, last_name) values (1, 'a', 'a@example.com', 'x', 'A', 'B')""");
        jdbcTemplate.update("insert into older.bank_account (id, user_id, bank, currency, name, joint) values (1000, 1, 'REVOLUT', 'HUF', 'Ours', true)");
        jdbcTemplate.update("""
                insert into older.statement_import (id, account_id, imported_at, first_day, last_day, row_count)
                values (1000, 1000, now(), '2026-12-01', '2026-12-01', 1)""");
        jdbcTemplate.update("""
                insert into older.bank_transaction (account_id, import_id, kind, started_at, completed_at, amount, fee, fingerprint)
                values (1000, 1000, 'TRANSFER', '2026-12-01', '2026-12-01', 100, 0, 'x')""");

        migrate("16");

        assertEquals(List.of(false), jdbcTemplate.queryForList("select paid_by_user from older.bank_transaction", Boolean.class));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void holdingsAndSalesFromBeforeAreNotPaidFromOutside() {
        migrate("16");
        jdbcTemplate.update("""
                insert into older.users (id, username, email, password, first_name, last_name) values (2, 'b', 'b@example.com', 'x', 'B', 'B')""");
        jdbcTemplate.update("insert into older.portfolio (id, user_id) values (2000, 2)");
        jdbcTemplate.update("insert into older.common_asset (id, asset_category, symbol) values (2000, 'STOCK', 'AAPL')");
        jdbcTemplate.update("""
                insert into older.portfolio_asset (current_price, price_when_bought, quantity, asset_id, portfolio_id) values (1, 1, 1, 2000, 2000)""");
        jdbcTemplate.update("""
                insert into older.manual_sale (user_id, holding_id, asset_id, sale_day, quantity, price, price_currency, purchase_price)
                values (2, 1, 2000, '2026-12-01', 1, 1, 'USD', 1)""");

        migrate("17");

        assertEquals(List.of(false, false), jdbcTemplate.queryForList("""
                select paid_from_outside from older.portfolio_asset union all select paid_from_outside from older.manual_sale""", Boolean.class));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void transactionsFromBeforeAreNotExcluded() {
        migrate("17");
        jdbcTemplate.update("""
                insert into older.users (id, username, email, password, first_name, last_name) values (3, 'c', 'c@example.com', 'x', 'C', 'B')""");
        jdbcTemplate.update("insert into older.bank_account (id, user_id, bank, currency, name, joint) values (3000, 3, 'REVOLUT', 'HUF', 'Mine', false)");
        jdbcTemplate.update("""
                insert into older.statement_import (id, account_id, imported_at, first_day, last_day, row_count)
                values (3000, 3000, now(), '2026-12-01', '2026-12-01', 1)""");
        jdbcTemplate.update("""
                insert into older.bank_transaction (account_id, import_id, kind, started_at, completed_at, amount, fee, fingerprint)
                values (3000, 3000, 'CARD', '2026-12-01', '2026-12-01', -100, 0, 'x')""");

        migrate("18");

        assertEquals(List.of(false), jdbcTemplate.queryForList("select excluded from older.bank_transaction", Boolean.class));
    }

    /** Undoing an import and deleting an account are one statement each, which Hibernate does not look into. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void moneyPaidBackOutlivesItsPaymentWithoutTheLink() {
        migrate("18");
        jdbcTemplate.update("""
                insert into older.users (id, username, email, password, first_name, last_name) values (4, 'd', 'd@example.com', 'x', 'D', 'B')""");
        jdbcTemplate.update("insert into older.bank_account (id, user_id, bank, currency, name, joint) values (4000, 4, 'REVOLUT', 'HUF', 'Mine', false)");
        jdbcTemplate.update("""
                insert into older.statement_import (id, account_id, imported_at, first_day, last_day, row_count)
                values (4000, 4000, now(), '2026-12-01', '2026-12-09', 2)""");
        jdbcTemplate.update("""
                insert into older.bank_transaction (id, account_id, import_id, kind, started_at, completed_at, amount, fee, fingerprint)
                values (4000, 4000, 4000, 'CARD', '2026-12-01', '2026-12-01', -100, 0, 'x'), (4001, 4000, 4000, 'TRANSFER', '2026-12-09', '2026-12-09', 50, 0, 'y')""");

        migrate("19");

        assertEquals(2, jdbcTemplate.queryForObject("select count(*) from older.bank_transaction where paid_back_for_id is null and not split_declined", Integer.class));
        jdbcTemplate.update("update older.bank_transaction set paid_back_for_id = 4000 where id = 4001");
        jdbcTemplate.update("delete from older.bank_transaction where id = 4000");
        assertEquals(List.of(4001L), jdbcTemplate.queryForList("select id from older.bank_transaction where paid_back_for_id is null", Long.class));

        jdbcTemplate.update("""
                insert into older.bank_transaction (id, account_id, import_id, kind, started_at, completed_at, amount, fee, fingerprint, paid_back_for_id)
                values (4002, 4000, 4000, 'CARD', '2026-12-01', '2026-12-01', -100, 0, 'x', null), (4003, 4000, 4000, 'TRANSFER', '2026-12-09', '2026-12-09', 50, 0, 'z', 4002)""");
        assertEquals(3, jdbcTemplate.update("delete from older.bank_transaction where account_id = 4000"));
    }

    /** As the app writes them. The unique constraint for the tests with H2 does not have the first rule. */
    private int addCategory(String name, Long parent) {
        return jdbcTemplate.update("insert into older.category (name, type, fixed, user_id, parent_id) values (?, 'SPENDING', false, 5, ?)", name, parent);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void categoriesFromBeforeHaveNoParentAndNamesAreUniqueWithinTheirCategory() {
        migrate("19");
        jdbcTemplate.update("""
                insert into older.users (id, username, email, password, first_name, last_name) values (5, 'e', 'e@example.com', 'x', 'E', 'B')""");
        jdbcTemplate.update("""
                insert into older.category (id, name, standard_key, type, fixed, user_id)
                values (5000, 'Car', null, 'SPENDING', true, 5), (5001, null, 'TRANSPORT', 'SPENDING', false, null), (5002, null, 'HEALTH', 'SPENDING', false, null)""");

        migrate("20");

        assertEquals(List.of("Car true", "TRANSPORT false", "HEALTH false"), jdbcTemplate.queryForList("""
                select coalesce(name, standard_key) || ' ' || fixed from older.category where parent_id is null order by id""", String.class));
        assertThrows(DuplicateKeyException.class, () -> addCategory("Car", null));
        assertEquals(1, addCategory("Fuel", null));
        assertEquals(1, addCategory("Fuel", 5000L));
        assertEquals(1, addCategory("Fuel", 5001L));
        assertThrows(DuplicateKeyException.class, () -> addCategory("Fuel", 5001L));
        assertThrows(DataIntegrityViolationException.class, () -> addCategory("Lost", 9999L));
        assertEquals(List.of("ix_category_parent", "uk_category_name", "uk_subcategory_name"), jdbcTemplate.queryForList("""
                select indexname from pg_indexes where schemaname = 'older' and tablename = 'category'
                and (indexdef like '%parent_id%') order by indexname""", String.class));
    }

    @Test
    void theCategoriesOfAUserCanBeDeletedWithTheirSubcategories() {
        User user = entities.persist(User.builder().username("f").email("f@example.com").password("x").firstName("F").lastName("B").build());
        Category transport = entities.persist(new Category(StandardCategory.TRANSPORT));
        Category moved = entities.persist(new Category(user, "Moved", CategoryType.SPENDING, false));
        moved.setParent(entities.persist(new Category(user, "Later", CategoryType.SPENDING, false)));
        Category fuel = new Category(user, "Fuel", CategoryType.SPENDING, false);
        fuel.setParent(transport);
        entities.persistAndFlush(fuel);

        categories.deleteSubcategoriesByUser(user);
        categories.deleteWholeByUser(user);

        assertEquals(List.of(transport), categories.findAll());
    }

    /** In a schema of its own, next to the one that is up to date. */
    private void migrate(String version) {
        Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas("older").target(version).load().migrate();
    }
}
