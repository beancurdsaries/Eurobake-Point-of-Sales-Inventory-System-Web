package com.eurobake.common.test;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.ActiveProfilesResolver;
import org.testcontainers.containers.JdbcDatabaseContainer;
import org.testcontainers.containers.MSSQLServerContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.oracle.OracleContainer;

/**
 * Runs a service's integration tests against a real database in Docker. Choose the vendor with
 * {@code -Dit.vendor=mysql|postgres|mssql|oracle}; the matching Spring profile supplies the Flyway
 * placeholders, so these tests prove the one migration script works on that vendor.
 */
public final class DatabaseVendors {

    private DatabaseVendors() {
    }

    public static String vendor() {
        return System.getProperty("it.vendor", "postgres");
    }

    @SuppressWarnings("resource")
    public static JdbcDatabaseContainer<?> container() {
        return switch (vendor()) {
            case "mysql" -> new MySQLContainer<>("mysql:8.4");
            case "postgres" -> new PostgreSQLContainer<>("postgres:17-alpine");
            case "mssql" -> new MSSQLServerContainer<>("mcr.microsoft.com/mssql/server:2022-latest").acceptLicense();
            case "oracle" -> new OracleContainer("gvenzl/oracle-free:23.7-slim-faststart");
            default -> throw new IllegalArgumentException("Unknown it.vendor " + vendor());
        };
    }

    /** Activates the vendor profile, for example {@code mssql}. */
    public static class Profile implements ActiveProfilesResolver {
        @Override
        public String[] resolve(Class<?> testClass) {
            return new String[]{vendor()};
        }
    }

    /** Import into a test to replace the configured datasource with a fresh container. */
    @TestConfiguration(proxyBeanMethods = false)
    public static class Container {
        @Bean
        @ServiceConnection
        JdbcDatabaseContainer<?> database() {
            return container();
        }
    }
}
