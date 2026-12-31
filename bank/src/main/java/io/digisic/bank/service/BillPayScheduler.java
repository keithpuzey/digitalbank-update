package io.digisic.bank.service;

import java.time.LocalDate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/*
 * Runs Bill Pay payments that are due. Fires every hour (io.digisic.bank.billpay.cron) and once
 * at startup so payments missed while the application was down are caught up.
 */
@Configuration
@EnableScheduling
public class BillPayScheduler {

	private static final Logger LOG = LoggerFactory.getLogger(BillPayScheduler.class);

	@Autowired
	private BillPayService billPayService;

	@EventListener(ApplicationReadyEvent.class)
	public void onStartup() {
		runDuePayments();
	}

	@Scheduled(cron = "${io.digisic.bank.billpay.cron:0 0 * * * *}")
	public int runDuePayments() {
		int processed = billPayService.runDuePayments(LocalDate.now());
		if (processed > 0) {
			LOG.info("Bill pay: processed {} due payment(s)", processed);
		}
		return processed;
	}
}
