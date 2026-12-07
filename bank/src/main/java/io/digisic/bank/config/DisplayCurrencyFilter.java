package io.digisic.bank.config;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.regex.Pattern;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import io.digisic.bank.service.CurrencyService;

/*
 * Lets customers type money amounts in their selected display currency. For known web form
 * posts, amount parameters are converted to USD (the account currency) before controllers see
 * them, so all business rules, limits and storage stay in USD. The values the user typed are kept
 * in the "dbFxOriginal" request attribute so forms can show them again after a validation error.
 * Runs after Spring Security (default lowest precedence), so the signed-in user's choice is known.
 */
@Component
public class DisplayCurrencyFilter extends OncePerRequestFilter {

    public static final String ORIGINAL_ATTR = "dbFxOriginal";

    /* Path pattern (relative to the context path) -> amount parameters to convert. */
    private static final Map<Pattern, Set<String>> AMOUNT_FIELDS = new LinkedHashMap<>();
    static {
        AMOUNT_FIELDS.put(Pattern.compile("/account/(deposit|withdraw|xfer-between)"), Set.of("amount"));
        AMOUNT_FIELDS.put(Pattern.compile("/account/(checking|savings)-add"), Set.of("openingBalance"));
        AMOUNT_FIELDS.put(Pattern.compile("/payments/send"), Set.of("amount"));
        AMOUNT_FIELDS.put(Pattern.compile("/goals"), Set.of("targetAmount"));
        AMOUNT_FIELDS.put(Pattern.compile("/goals/\\d+/(contribute|withdraw)"), Set.of("amount"));
        AMOUNT_FIELDS.put(Pattern.compile("/budgets"), Set.of("monthlyLimit"));
        AMOUNT_FIELDS.put(Pattern.compile("/billpay/payments"), Set.of("amount"));
        AMOUNT_FIELDS.put(Pattern.compile("/cards/\\d+/limits"), Set.of("dailySpendLimit", "dailyAtmLimit"));
        AMOUNT_FIELDS.put(Pattern.compile("/loans/apply"), Set.of("amount", "annualIncome", "monthlyDebts"));
        AMOUNT_FIELDS.put(Pattern.compile("/loans/\\d+/pay"), Set.of("amount"));
        AMOUNT_FIELDS.put(Pattern.compile("/external/xfer-visa-process"), Set.of("extAmount"));
        AMOUNT_FIELDS.put(Pattern.compile("/credit/credit-app"), Set.of("annualIncome"));
    }

    @Autowired private CurrencyService currencyService;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equalsIgnoreCase(request.getMethod()) || fieldsFor(request) == null;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        CurrencyService.Ccy ccy = currencyService.current();
        if (ccy == CurrencyService.Ccy.USD) {
            chain.doFilter(request, response);
            return;
        }
        BigDecimal rate = currencyService.rate(ccy);
        Map<String, String[]> params = new LinkedHashMap<>(request.getParameterMap());
        Map<String, String> original = new LinkedHashMap<>();
        for (String name : fieldsFor(request)) {
            String[] values = params.get(name);
            if (values == null || values.length == 0) continue;
            original.put(name, values[0]);
            String usd = toUsd(values[0], rate);
            if (usd != null) params.put(name, new String[] { usd });
        }
        request.setAttribute(ORIGINAL_ATTR, original);
        chain.doFilter(new ParameterOverrideRequest(request, params), response);
    }

    /* Converts a display-currency amount to a USD string; returns null (leave as typed) if not a number. */
    static String toUsd(String raw, BigDecimal rate) {
        if (raw == null) return null;
        String cleaned = raw.replaceAll("[\\s,]", "").replaceAll("^[^0-9.\\-]+", "");
        if (cleaned.isEmpty()) return null;
        try {
            return new BigDecimal(cleaned).divide(rate, 2, RoundingMode.HALF_UP).toPlainString();
        } catch (NumberFormatException | ArithmeticException e) {
            return null;
        }
    }

    private static Set<String> fieldsFor(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        for (Map.Entry<Pattern, Set<String>> e : AMOUNT_FIELDS.entrySet())
            if (e.getKey().matcher(path).matches()) return e.getValue();
        return null;
    }

    private static class ParameterOverrideRequest extends HttpServletRequestWrapper {
        private final Map<String, String[]> params;

        ParameterOverrideRequest(HttpServletRequest request, Map<String, String[]> params) {
            super(request);
            this.params = Collections.unmodifiableMap(params);
        }

        @Override public String getParameter(String name) {
            String[] v = params.get(name);
            return v == null || v.length == 0 ? null : v[0];
        }
        @Override public Map<String, String[]> getParameterMap() { return params; }
        @Override public Enumeration<String> getParameterNames() { return Collections.enumeration(params.keySet()); }
        @Override public String[] getParameterValues(String name) { return params.get(name); }
    }
}
