package io.digisic.bank.platform;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Component;

/** Formatting helpers for the vertical templates (exposed to Thymeleaf as @vfmt). */
@Component("vfmt")
public class VFmt {

    private static final DateTimeFormatter D = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm", Locale.ENGLISH);

    @org.springframework.beans.factory.annotation.Autowired private io.digisic.bank.service.CurrencyService currency;

    private static final java.util.regex.Pattern USD_IN_TEXT = java.util.regex.Pattern.compile("\\$(\\d[\\d,]*(?:\\.\\d+)?)");

    /** Amounts are stored in USD; they are shown in the signed-in user's display currency (chosen from the avatar menu). */
    public String money(Object o) {
        if (o == null) return "";
        BigDecimal b = o instanceof BigDecimal bd ? bd : new BigDecimal(o.toString());
        return currency.fmt(b);
    }

    /** Rewrites "$25.00" style amounts in a message into the display currency. */
    public String localise(String message) {
        if (message == null || !currency.isConverted()) return message;
        java.util.regex.Matcher m = USD_IN_TEXT.matcher(message);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String shown = money(new BigDecimal(m.group(1).replace(",", "")));
            m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(shown));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** The text of a typed amount (display currency) converted to USD for storage; null when not a number. */
    public String toUsd(String typed) {
        if (typed == null || typed.isBlank() || !currency.isConverted()) return typed;
        try {
            return new BigDecimal(typed.replaceAll("[\\s,]", "")).divide(currency.rate(), 2, java.math.RoundingMode.HALF_UP).toPlainString();
        } catch (NumberFormatException | ArithmeticException e) {
            return typed;
        }
    }

    /** A stored USD amount as a plain number in the display currency, for pre-filling form fields. */
    public String toDisplayPlain(BigDecimal usd) {
        if (usd == null || !currency.isConverted()) return usd == null ? null : usd.stripTrailingZeros().toPlainString();
        return currency.convert(usd).toPlainString();
    }

    public String num(Object o) {
        if (o == null) return "";
        if (o instanceof BigDecimal b) return b.stripTrailingZeros().scale() < 0 ? b.setScale(0).toPlainString() : b.toPlainString();
        return NumberFormat.getIntegerInstance(Locale.US).format(((Number) o).longValue());
    }

    public String date(Object o) {
        LocalDate d = toDate(o);
        return d == null ? "" : D.format(d);
    }

    public String datetime(Object o) {
        LocalDateTime t = toDateTime(o);
        return t == null ? "" : DT.format(t);
    }

    /** The value of a field formatted for display according to its type. */
    public String cell(EntityDef.Field f, Map<String, Object> row) {
        Object o = row.get(f.column);
        if (o == null) return "";
        switch (f.type) {
            case MONEY: return money(o);
            case DATE: return date(o);
            case DATETIME: return datetime(o);
            case FLAG: return ((Number) o).intValue() == 1 ? "Yes" : "No";
            case REF: {
                Object l = row.get(f.getLabelColumn());
                return l == null ? "#" + o : l.toString();
            }
            case INT: return o.toString();
            case DECIMAL: return o instanceof BigDecimal b ? b.stripTrailingZeros().toPlainString() : o.toString();
            default: return o.toString();
        }
    }

    public String title(EntityDef e, Map<String, Object> row) {
        Object t = row.get(e.titleField);
        EntityDef.Field f = e.field(e.titleField);
        if (f != null && f.isRef() && row.get(f.getLabelColumn()) != null) t = row.get(f.getLabelColumn());
        return t == null ? e.label + " #" + row.get("id") : t.toString();
    }

    public String kpi(VerticalDef.Kpi k, Number n) {
        if (n == null) return "0";
        return k.format == VerticalDef.Format.MONEY ? money(n) : NumberFormat.getIntegerInstance(Locale.US).format(n.longValue());
    }

    /** Bootstrap colour class for a status word. */
    public String statusClass(Object status) {
        if (status == null) return "secondary";
        String s = status.toString().toUpperCase();
        if (s.matches(".*(CANCEL|REJECT|FAIL|EXCEPTION|LAPSED|OVERDUE|NO_SHOW|EXPIRED|DECLINED|RETURNED|SUSPENDED|HIGH).*")) return "danger";
        if (s.matches(".*(COMPLETE|DELIVER|APPROVED|PAID|ACTIVE|ISSUED|RESOLVED|CONFIRMED|ACCEPTED|NORMAL|AVAILABLE|REFILLED|DONE).*")) return "success";
        if (s.matches(".*(PENDING|REQUEST|REVIEW|INFO|SUBMITTED|QUOTED|SCHEDULED|BOOKED|CREATED|PLACED|ORDERED|LOW|REPORTED|INVESTIGATING).*")) return "warning";
        return "info";
    }

    public String stars(Object rating) {
        if (rating == null) return "";
        int n = (int) Math.round(((Number) rating).doubleValue());
        return "★".repeat(Math.max(0, Math.min(5, n))) + "☆".repeat(Math.max(0, 5 - Math.min(5, n)));
    }

    /** Rows of one status, for board columns. */
    public java.util.List<Map<String, Object>> column(java.util.List<Map<String, Object>> rows, String status) {
        java.util.List<Map<String, Object>> out = new java.util.ArrayList<>();
        if (rows != null) for (Map<String, Object> r : rows) if (status.equals(String.valueOf(r.get("status")))) out.add(r);
        return out;
    }

    /** Sum of a numeric field over rows. */
    public java.math.BigDecimal sum(java.util.List<Map<String, Object>> rows, String field) {
        java.math.BigDecimal s = java.math.BigDecimal.ZERO;
        if (rows != null && field != null) for (Map<String, Object> r : rows) {
            Object o = r.get(field);
            if (o instanceof Number n) s = s.add(new java.math.BigDecimal(n.toString()));
        }
        return s;
    }

    public String pretty(String s) {
        if (s == null) return "";
        if (s.isEmpty()) return s;
        // Status-style codes (UPPER_CASE) become "Upper case"; names that already have mixed case (MediPlus Pharmacy, Vitamin D3) are left alone.
        boolean code = s.equals(s.toUpperCase());
        String t = s.replace('_', ' ');
        if (code) t = t.toLowerCase();
        return Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    private static LocalDate toDate(Object o) {
        if (o == null) return null;
        if (o instanceof java.sql.Date d) return d.toLocalDate();
        if (o instanceof Timestamp t) return t.toLocalDateTime().toLocalDate();
        if (o instanceof LocalDate d) return d;
        if (o instanceof LocalDateTime t) return t.toLocalDate();
        if (o instanceof java.util.Date d) return new java.sql.Date(d.getTime()).toLocalDate();
        return null;
    }

    private static LocalDateTime toDateTime(Object o) {
        if (o == null) return null;
        if (o instanceof Timestamp t) return t.toLocalDateTime();
        if (o instanceof LocalDateTime t) return t;
        if (o instanceof java.sql.Date d) return d.toLocalDate().atStartOfDay();
        if (o instanceof LocalDate d) return d.atStartOfDay();
        if (o instanceof java.util.Date d) return new Timestamp(d.getTime()).toLocalDateTime();
        return null;
    }
}
