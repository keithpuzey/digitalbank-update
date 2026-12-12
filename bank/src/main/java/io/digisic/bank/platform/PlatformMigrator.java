package io.digisic.bank.platform;

import java.sql.Connection;
import java.util.HashMap;
import java.util.Map;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationInfoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Runs the platform's Flyway migrations (scripts in classpath:db/migration, history table platform_schema_history).
 *
 * Flyway is deliberately NOT a Spring bean and Spring Boot's Flyway auto-configuration is switched off: with
 * spring.jpa.defer-datasource-initialization=true (used by the Docker/Tomcat deployments) Boot would make the
 * Flyway bean wait for Hibernate while Hibernate waits for Flyway, and the application fails to start with
 * "Circular depends-on relationship between 'flyway' and 'entityManagerFactory'". The migrations only touch the
 * platform tables, so they can safely run after Hibernate has updated the bank's own tables (see PlatformBootstrap).
 */
@Component
public class PlatformMigrator {

    private static final Logger LOG = LoggerFactory.getLogger(PlatformMigrator.class);

    private final DataSource dataSource;
    private Flyway flyway;

    @Value("${io.digisic.platform.flyway.locations:classpath:db/migration}") private String locations;
    @Value("${io.digisic.platform.flyway.table:platform_schema_history}") private String table;

    public PlatformMigrator(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    private synchronized Flyway flyway() {
        if (flyway == null) {
            String product = productName();
            String p = product.toLowerCase();
            Map<String, String> ph = new HashMap<>();
            if (p.contains("postgres")) {
                ph.put("pk", "BIGSERIAL PRIMARY KEY");
                ph.put("ts", "TIMESTAMP");
            } else if (p.contains("mysql") || p.contains("mariadb")) {
                ph.put("pk", "BIGINT AUTO_INCREMENT PRIMARY KEY");
                ph.put("ts", "DATETIME");
            } else if (p.contains("microsoft") || p.contains("sql server")) {
                ph.put("pk", "BIGINT IDENTITY(1,1) PRIMARY KEY");
                ph.put("ts", "DATETIME2");
            } else {
                ph.put("pk", "BIGINT AUTO_INCREMENT PRIMARY KEY");
                ph.put("ts", "TIMESTAMP");
            }
            LOG.info("Platform schema migration: database '{}' -> pk={}, ts={}", product, ph.get("pk"), ph.get("ts"));
            flyway = Flyway.configure()
                    .dataSource(dataSource)
                    .locations(locations)
                    .table(table)
                    .baselineOnMigrate(true)
                    .baselineVersion("1")
                    .validateOnMigrate(true)
                    .placeholders(ph)
                    .load();
        }
        return flyway;
    }

    private String productName() {
        try (Connection c = dataSource.getConnection()) {
            return c.getMetaData().getDatabaseProductName();
        } catch (Exception e) {
            LOG.warn("Could not detect database product: {}", e.getMessage());
            return "H2";
        }
    }

    public MigrationInfoService info() { return flyway().info(); }
    public MigrationInfo current() { return info().current(); }
    public int pending() { return info().pending().length; }

    /** @return number of migrations that were pending before the call */
    public int migrate() {
        int before = pending();
        flyway().migrate();
        return before;
    }
}
