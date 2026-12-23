package com.insurance.support;

import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Gives every integration test run a clean database: Flyway drops all objects
 * in the test schema (insurance_test) and applies V1 + V2 again. The demo data
 * migration (db/demo) is not loaded in tests.
 */
@TestConfiguration
public class TestDatabaseConfig {

    @Bean
    public FlywayMigrationStrategy cleanMigrateStrategy() {
        return flyway -> {
            flyway.clean();
            flyway.migrate();
        };
    }
}
