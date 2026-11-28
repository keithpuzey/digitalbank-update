package io.digisic.bank.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class StatementCsvTest {

	@Test
	void textCellNeutralisesFormulasAndQuotes() {
		assertEquals("'=SUM(A1)", StatementService.textCell("=SUM(A1)"));
		assertEquals("'+1", StatementService.textCell("+1"));
		assertEquals("'-2+3", StatementService.textCell("-2+3"));
		assertEquals("'@cmd", StatementService.textCell("@cmd"));
		assertEquals("'\tx", StatementService.textCell("\tx"));
		assertEquals("\"'\rx\"", StatementService.textCell("\rx"));
		assertEquals("\"'=1,2\"", StatementService.textCell("=1,2"));
		assertEquals("\"a \"\"b\"\", c\"", StatementService.textCell("a \"b\", c"));
		assertEquals("\"line1\nline2\"", StatementService.textCell("line1\nline2"));
		assertEquals("Plain text", StatementService.textCell("Plain text"));
		assertEquals("", StatementService.textCell(null));
	}

	@Test
	void periodValidation() {
		LocalDate[] r = StatementService.resolvePeriod("2026-02", null, null);
		assertEquals(LocalDate.of(2026, 2, 28), r[1]);
		StatementService.resolvePeriod(null, "2024-01-01", "2024-12-31"); // 366 days (leap year) is allowed
		assertThrows(StatementService.StatementException.class,
				() -> StatementService.resolvePeriod(null, "2025-01-01", "2026-01-02"));
		assertThrows(StatementService.StatementException.class,
				() -> StatementService.resolvePeriod(null, "2026-11-02", "2026-11-01"));
	}

	@Test
	void p2pAmountParsing() {
		assertEquals(new BigDecimal("1234.50"), P2PPaymentService.parseAmount("$1,234.5"));
		assertEquals(new BigDecimal("25.00"), P2PPaymentService.parseAmount("25.000"));
		assertThrows(P2PPaymentService.P2PValidationException.class, () -> P2PPaymentService.parseAmount("1.005"));
		assertThrows(P2PPaymentService.P2PValidationException.class, () -> P2PPaymentService.parseAmount("0"));
		assertThrows(P2PPaymentService.P2PValidationException.class, () -> P2PPaymentService.parseAmount("-5"));
		assertThrows(P2PPaymentService.P2PValidationException.class, () -> P2PPaymentService.parseAmount("1e3"));
	}
}
