package io.digisic.bank;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;


// Spring Boot's Flyway auto-configuration is excluded in code (not only by property) so that no configuration file can
// switch it back on: it deadlocks against Hibernate when spring.jpa.defer-datasource-initialization=true.
// The platform migrations are run by io.digisic.bank.platform.PlatformMigrator instead.
@org.springframework.boot.web.servlet.ServletComponentScan(basePackages = "io.digisic.bank.service")
@SpringBootApplication(exclude = org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration.class)
public class DigitalBankApplication extends SpringBootServletInitializer {

	@Override
	protected SpringApplicationBuilder configure(SpringApplicationBuilder application) {
		return application.sources(DigitalBankApplication.class);
	}

	public static void main(String[] args) {
		SpringApplication.run(DigitalBankApplication.class, args);
	}

}
