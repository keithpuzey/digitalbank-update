package io.digisic.bank.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import io.digisic.bank.model.FxRate;
import io.digisic.bank.model.UserCurrency;
import io.digisic.bank.repository.FxRateRepository;
import io.digisic.bank.repository.UserCurrencyRepository;

/*
 * Display-currency support. All money is stored and processed in USD; this service converts
 * USD amounts into the signed-in user's preferred display currency using fixed demo rates
 * (editable by admins). Templates use it as @money.fmt(amount) / @money.signed(amount).
 */
@Service("money")
public class CurrencyService {

	private static final Logger LOG = LoggerFactory.getLogger(CurrencyService.class);
	public static final String BASE = "USD";
	private static final String REQUEST_ATTR = CurrencyService.class.getName() + ".code";

	/** Supported display currencies with default demo rates (units per 1 USD). */
	public enum Ccy {
		USD("$", "US Dollar", "us", 2, "1"),
		EUR("€", "Euro", "eu", 2, "0.92"),
		GBP("£", "British Pound", "gb", 2, "0.79"),
		CAD("CA$", "Canadian Dollar", "ca", 2, "1.36"),
		AUD("A$", "Australian Dollar", "au", 2, "1.52"),
		JPY("¥", "Japanese Yen", "jp", 0, "151.50"),
		CHF("CHF ", "Swiss Franc", "ch", 2, "0.88"),
		INR("₹", "Indian Rupee", "in", 2, "83.30"),
		MXN("MX$", "Mexican Peso", "mx", 2, "17.10"),
		CNY("CN¥", "Chinese Yuan", "cn", 2, "7.24");

		private final String symbol, label, flag;
		private final int decimals;
		private final BigDecimal defaultRate;

		Ccy(String symbol, String label, String flag, int decimals, String defaultRate) {
			this.symbol = symbol; this.label = label; this.flag = flag; this.decimals = decimals;
			this.defaultRate = new BigDecimal(defaultRate);
		}
		public String getCode() { return name(); }
		public String getSymbol() { return symbol; }
		public String getLabel() { return label; }
		public String getFlag() { return flag; }
		public int getDecimals() { return decimals; }
		public BigDecimal getDefaultRate() { return defaultRate; }

		public static Ccy of(String code) {
			if (code == null) return null;
			try { return valueOf(code.trim().toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException e) { return null; }
		}
	}

	@Autowired private FxRateRepository rateRepository;
	@Autowired private UserCurrencyRepository preferenceRepository;

	/* In-memory copy of the rate table; refreshed on startup and whenever an admin edits a rate. */
	private final Map<Ccy, BigDecimal> rates = new ConcurrentHashMap<>();

	@EventListener(ApplicationReadyEvent.class)
	@Transactional
	public void initRates() {
		for (Ccy c : Ccy.values()) {
			if (c == Ccy.USD) continue;
			if (!rateRepository.existsById(c.name())) rateRepository.save(new FxRate(c.name(), c.getDefaultRate(), "system"));
		}
		reloadRates();
		LOG.info("** Display currencies loaded: {}", rates.keySet());
	}

	public void reloadRates() {
		rates.put(Ccy.USD, BigDecimal.ONE);
		for (FxRate r : rateRepository.findAll()) {
			Ccy c = Ccy.of(r.getCurrencyCode());
			if (c != null && c != Ccy.USD) rates.put(c, r.getUnitsPerUsd());
		}
	}

	// ------------------------------------------------------------------ preferences

	public Ccy current() {
		RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
		if (attrs != null) {
			Object cached = attrs.getAttribute(REQUEST_ATTR, RequestAttributes.SCOPE_REQUEST);
			if (cached instanceof Ccy) return (Ccy) cached;
		}
		Ccy c = Ccy.USD;
		String user = currentUsername();
		if (user != null) {
			c = preferenceRepository.findByUsername(user).map(p -> Ccy.of(p.getCurrencyCode())).orElse(null);
			if (c == null) c = Ccy.USD;
		}
		if (attrs != null) attrs.setAttribute(REQUEST_ATTR, c, RequestAttributes.SCOPE_REQUEST);
		return c;
	}

	@Transactional
	public Ccy setPreference(String username, String code) {
		Ccy c = Ccy.of(code);
		if (c == null) throw new IllegalArgumentException("Unsupported currency: " + code);
		UserCurrency pref = preferenceRepository.findByUsername(username).orElseGet(() -> new UserCurrency(username, c.name()));
		pref.setCurrencyCode(c.name());
		preferenceRepository.save(pref);
		RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
		if (attrs != null) attrs.removeAttribute(REQUEST_ATTR, RequestAttributes.SCOPE_REQUEST);
		return c;
	}

	public void deletePreference(String username) {
		preferenceRepository.deleteByUsername(username);
	}

	// ------------------------------------------------------------------ rates (admin)

	public BigDecimal rate(Ccy c) {
		return rates.getOrDefault(c, c.getDefaultRate());
	}

	public List<FxRate> rateTable() {
		List<FxRate> list = new ArrayList<>(rateRepository.findAll());
		list.sort(Comparator.comparing(r -> Ccy.of(r.getCurrencyCode()) == null ? 99 : Ccy.of(r.getCurrencyCode()).ordinal()));
		return list;
	}

	@Transactional
	public void updateRate(String code, BigDecimal unitsPerUsd, String updatedBy) {
		Ccy c = Ccy.of(code);
		if (c == null || c == Ccy.USD) throw new IllegalArgumentException("Unsupported currency: " + code);
		if (unitsPerUsd == null || unitsPerUsd.signum() <= 0 || unitsPerUsd.compareTo(new BigDecimal("100000")) > 0)
			throw new IllegalArgumentException("Rate must be greater than 0 and at most 100,000.");
		FxRate r = rateRepository.findById(c.name()).orElseGet(() -> new FxRate(c.name(), unitsPerUsd, updatedBy));
		r.update(unitsPerUsd.setScale(6, RoundingMode.HALF_UP), updatedBy);
		rateRepository.save(r);
		reloadRates();
	}

	// ------------------------------------------------------------------ template helpers

	public List<Ccy> getOptions() { return Arrays.asList(Ccy.values()); }
	public String code() { return current().name(); }
	public String symbol() { return current().getSymbol(); }
	public String flag() { return current().getFlag(); }
	public int decimals() { return current().getDecimals(); }
	public BigDecimal rate() { return rate(current()); }
	public boolean isConverted() { return current() != Ccy.USD; }

	/** USD amount converted to the display currency. */
	public BigDecimal convert(Number usd) {
		if (usd == null) return null;
		Ccy c = current();
		return toBigDecimal(usd).multiply(rate(c)).setScale(c.getDecimals(), RoundingMode.HALF_UP);
	}

	/** "€1,234.56" / "-€1,234.56" in the display currency. */
	public String fmt(Number usd) {
		if (usd == null) return "";
		BigDecimal v = convert(usd);
		return (v.signum() < 0 ? "-" : "") + current().getSymbol() + number(v.abs(), current().getDecimals());
	}

	/** "+€1,234.56" / "-€1,234.56", for transaction amounts. */
	public String signed(Number usd) {
		if (usd == null) return "";
		BigDecimal v = convert(usd);
		return (v.signum() < 0 ? "-" : "+") + current().getSymbol() + number(v.abs(), current().getDecimals());
	}

	/** Always-USD formatting, e.g. to show the processed amount alongside a converted one. */
	public String usd(Number usd) {
		if (usd == null) return "";
		BigDecimal v = toBigDecimal(usd).setScale(2, RoundingMode.HALF_UP);
		return (v.signum() < 0 ? "-$" : "$") + number(v.abs(), 2);
	}

	/** e.g. "1 USD = 0.92 EUR". */
	public String rateLabel() {
		Ccy c = current();
		return "1 USD = " + rate(c).stripTrailingZeros().toPlainString() + " " + c.name();
	}

	/** Plain number in the display currency for pre-filling amount inputs, e.g. "1975.00". */
	public String input(Number usd) {
		if (usd == null) return "";
		return convert(usd).toPlainString();
	}

	/** Like {@link #input(Number)} for a USD amount held as text; unparsable text is returned unchanged. */
	public String inputText(String usd) {
		if (usd == null || usd.isBlank()) return usd;
		try {
			return input(new BigDecimal(usd.trim()));
		} catch (NumberFormatException e) {
			return usd;
		}
	}

	private static final java.util.regex.Pattern USD_IN_TEXT =
			java.util.regex.Pattern.compile("(-?)\\$\\s?(\\d[\\d,]*(?:\\.\\d+)?)");

	/** Rewrites "$1,234.56" amounts in a user-facing message into the display currency. */
	public String localize(String message) {
		if (message == null || current() == Ccy.USD) return message;
		java.util.regex.Matcher m = USD_IN_TEXT.matcher(message);
		StringBuilder sb = new StringBuilder();
		while (m.find()) {
			BigDecimal v = new BigDecimal(m.group(2).replace(",", ""));
			if (!m.group(1).isEmpty()) v = v.negate();
			m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(fmt(v)));
		}
		m.appendTail(sb);
		return sb.toString();
	}

	private static String number(BigDecimal v, int decimals) {
		DecimalFormat df = new DecimalFormat(decimals == 0 ? "#,##0" : "#,##0." + "0".repeat(decimals),
				DecimalFormatSymbols.getInstance(Locale.US));
		return df.format(v);
	}

	private static BigDecimal toBigDecimal(Number n) {
		return n instanceof BigDecimal ? (BigDecimal) n : new BigDecimal(n.toString());
	}

	private static String currentUsername() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) return null;
		return auth.getName();
	}
}
