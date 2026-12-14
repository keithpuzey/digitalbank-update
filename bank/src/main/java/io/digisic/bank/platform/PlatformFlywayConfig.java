package io.digisic.bank.platform;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables the scheduled usage-log flush; schema migration itself lives in {@link PlatformMigrator}. */
@Configuration
@EnableScheduling
public class PlatformFlywayConfig {
}
