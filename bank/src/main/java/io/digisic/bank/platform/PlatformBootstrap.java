package io.digisic.bank.platform;

import java.util.List;

import org.flywaydb.core.api.MigrationInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Start-up sequence for the platform: confirm the schemas are current (Flyway migrates the platform tables here),
 * verify code and tables agree, create settings rows, load demo catalogues and apply log retention.
 */
@Component
public class PlatformBootstrap implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(PlatformBootstrap.class);

    private final PlatformMigrator flyway;
    private final VerticalRegistry registry;
    private final VerticalSettings settings;
    private final SchemaVerifier verifier;
    private final DemoDataService demo;
    private final UsageService usage;
    private final JdbcTemplate jdbc;

    @Value("${io.digisic.platform.seed-on-startup:true}") private boolean seedOnStartup;
    @Value("${io.digisic.platform.schema.fail-on-mismatch:true}") private boolean failOnMismatch;
    @Value("${io.digisic.platform.usage.retention-days:90}") private int retentionDays;
    @Value("${io.digisic.platform.demo-history-days:0}") private int demoHistoryDays;

    public PlatformBootstrap(PlatformMigrator flyway, VerticalRegistry registry, VerticalSettings settings, SchemaVerifier verifier,
                             DemoDataService demo, UsageService usage, JdbcTemplate jdbc) {
        this.flyway = flyway;
        this.registry = registry;
        this.settings = settings;
        this.verifier = verifier;
        this.demo = demo;
        this.usage = usage;
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        MigrationInfo current = flyway.current();
        int pending = flyway.pending();
        LOG.info("Platform schema is at version {} ({} pending migrations)", current == null ? "none" : current.getVersion(), pending);
        if (pending > 0) {
            LOG.info("Applying {} pending migration(s)", pending);
            flyway.migrate();
        }

        List<SchemaVerifier.Check> checks = verifier.verify();
        long bad = checks.stream().filter(c -> !c.isOk()).count();
        if (bad > 0) {
            StringBuilder sb = new StringBuilder("Schema mismatch between vertical definitions and database:");
            for (SchemaVerifier.Check c : checks) {
                if (!c.isOk()) sb.append("\n  ").append(c.vertical).append('/').append(c.entity).append(" (").append(c.table).append("): ")
                        .append(c.tableMissing ? "table missing" : "missing columns " + c.missing);
            }
            if (failOnMismatch) throw new IllegalStateException(sb.toString());
            LOG.error(sb.toString());
        } else {
            LOG.info("Schema check passed: {} tables across {} verticals", checks.size(), registry.all().size());
        }

        settings.ensureRows(registry.keys());
        usage.markReady();
        if (seedOnStartup) {
            List<String> seeded = demo.seedMissing();
            if (!seeded.isEmpty()) LOG.info("Loaded demo catalogues for: {}", seeded);
        }
        int purged = usage.purgeOlderThan(retentionDays);
        if (purged > 0) LOG.info("Purged {} usage rows older than {} days", purged, retentionDays);
        if (demoHistoryDays > 0) {
            Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM platform_request_log", Integer.class);
            if (existing != null && existing == 0) demo.generateUsageHistory(demoHistoryDays);
        }
    }
}
