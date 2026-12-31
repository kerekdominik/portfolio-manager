package com.portfolio;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        jdbcTemplate.execute("drop schema if exists before_v14 cascade");
    }

    /** Without a transaction, whose locks the migration would wait for. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void whatWasRememberedForAPartnerCountsForMoneySentAndReceived() {
        migrate("13");
        jdbcTemplate.update("""
                insert into before_v14.users (id, username, email, password, first_name, last_name) values (1, 'a', 'a@example.com', 'x', 'A', 'B')""");
        jdbcTemplate.update("insert into before_v14.category (id, name, type, fixed, user_id) values (1000, 'Rent', 'SPENDING', true, 1)");
        jdbcTemplate.update("""
                insert into before_v14.category_rule (user_id, remembered_by, remembered_value, category_id)
                values (1, 'PARTNER', 'hash', 1000), (1, 'SHOP', 'Bean Cafe', 1000)""");

        migrate("14");

        assertEquals(List.of("PARTNER_RECEIVED hash 1000", "PARTNER_SENT hash 1000", "SHOP Bean Cafe 1000"), jdbcTemplate.queryForList("""
                select remembered_by || ' ' || remembered_value || ' ' || category_id from before_v14.category_rule order by remembered_by""", String.class));
    }

    /** In a schema of its own, next to the one that is up to date. */
    private void migrate(String version) {
        Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas("before_v14").target(version).load().migrate();
    }
}
