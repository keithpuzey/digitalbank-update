package io.digisic.bank.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

import io.digisic.bank.model.AuditChannel;
import io.digisic.bank.repository.AuditEventRepository;

/*
 * Time series behind the admin dashboard's "Audit activity" card: audit events bucketed by hour (today)
 * or by day, grouped by event, channel or location, with an include/exclude filter on any one of those.
 */
@Service
public class AuditActivityService {

	/** Longest custom range the dashboard will aggregate. */
	public static final int MAX_DAYS = 90;
	/** Longest range that can be shown hour by hour. */
	public static final int MAX_HOURLY_DAYS = 3;
	/** Series drawn before the rest are folded into "Other". */
	public static final int MAX_SERIES = 6;
	public static final String OTHER = "__OTHER__";
	public static final String UNKNOWN = "UNKNOWN";
	private static final int MAX_OPTIONS = 12;
	private static final DateTimeFormatter ISO_MINUTE = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm", Locale.ROOT);
	private static final DateTimeFormatter DAY_HOUR_LABEL = DateTimeFormatter.ofPattern("MMM d HH:00", Locale.ENGLISH);
	private static final DateTimeFormatter DAY_LABEL = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);

	public enum Dimension {
		EVENT, CHANNEL, LOCATION;

		public static Dimension of(String s, Dimension fallback) {
			if (s == null) return fallback;
			try { return valueOf(s.trim().toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException e) { return fallback; }
		}
	}

	public enum Span {
		TODAY, D7, D30, CUSTOM;

		public static Span of(String s) {
			if (s == null) return D7;
			switch (s.trim().toLowerCase(Locale.ROOT)) {
				case "today": return TODAY;
				case "30d": return D30;
				case "custom": return CUSTOM;
				default: return D7;
			}
		}
	}

	/** A resolved date range split into buckets (hours, optionally limited to an hour-of-day range, or days). */
	public static final class Window {
		public final LocalDate fromDate;
		public final LocalDate toDate;
		public final boolean hourly;
		public final int fromHour;
		public final int toHour;
		public final List<String> labels;
		/** Local start and end of each bucket (ISO, to the minute) when hourly, so a click can open that exact hour. */
		public final List<String> starts;
		public final List<String> ends;
		private final ZoneId zone;
		private final ZonedDateTime start;
		private final ZonedDateTime end;
		private final int hoursPerDay;

		Window(LocalDate fromDate, LocalDate toDate, boolean hourly, ZoneId zone) {
			this(fromDate, toDate, hourly, 0, 23, zone);
		}

		Window(LocalDate fromDate, LocalDate toDate, boolean hourly, int fromHour, int toHour, ZoneId zone) {
			this.fromDate = fromDate;
			this.toDate = toDate;
			this.hourly = hourly;
			this.fromHour = hourly ? fromHour : 0;
			this.toHour = hourly ? toHour : 23;
			this.hoursPerDay = this.toHour - this.fromHour + 1;
			this.zone = zone;
			this.start = fromDate.atStartOfDay(zone);
			this.end = toDate.plusDays(1).atStartOfDay(zone);
			List<String> l = new ArrayList<>(), st = new ArrayList<>(), en = new ArrayList<>();
			if (hourly) {
				boolean multiDay = !fromDate.equals(toDate);
				for (LocalDate d = fromDate; !d.isAfter(toDate); d = d.plusDays(1)) {
					for (int h = this.fromHour; h <= this.toHour; h++) {
						LocalDateTime t = d.atTime(h, 0);
						l.add(multiDay ? DAY_HOUR_LABEL.format(t) : String.format("%02d:00", h));
						st.add(ISO_MINUTE.format(t));
						en.add(ISO_MINUTE.format(t.plusHours(1)));
					}
				}
			} else {
				for (LocalDate d = fromDate; !d.isAfter(toDate); d = d.plusDays(1)) l.add(DAY_LABEL.format(d));
			}
			this.labels = List.copyOf(l);
			this.starts = List.copyOf(st);
			this.ends = List.copyOf(en);
		}

		public Date startDate() { return Date.from(start.toInstant()); }
		public Date endDate() { return Date.from(end.toInstant()); }
		public int buckets() { return labels.size(); }

		/** Bucket index for a timestamp, or -1 when it falls outside the window (or outside the hour-of-day range). */
		public int bucketOf(Date ts) {
			if (ts == null) return -1;
			Instant i = Instant.ofEpochMilli(ts.getTime());
			if (i.isBefore(start.toInstant()) || !i.isBefore(end.toInstant())) return -1;
			ZonedDateTime z = i.atZone(zone);
			int day = (int) ChronoUnit.DAYS.between(fromDate, z.toLocalDate());
			if (!hourly) return day;
			int h = z.getHour();
			if (h < fromHour || h > toHour) return -1;
			return day * hoursPerDay + (h - fromHour);
		}
	}

	public record Series(String key, String label, long total, long[] data) {}
	public record Option(String key, String label) {}
	public record Top(String label, long count) {}
	public record Report(String range, String from, String to, boolean hourly, int fromHour, int toHour,
			List<String> labels, List<String> starts, List<String> ends, List<Series> series,
			long total, long failed, Top topChannel, Top topLocation, List<Option> options) {}

	private final AuditEventRepository repository;
	private final ZoneId zone = ZoneId.systemDefault();

	public AuditActivityService(AuditEventRepository repository) {
		this.repository = repository;
	}

	public Window window(Span span, LocalDate from, LocalDate to, LocalDate today) {
		return window(span, from, to, today, false, 0, 23);
	}

	/**
	 * Resolves a range name and optional custom dates; invalid custom input falls back to the last 7 days.
	 * "Today" is always hourly. A custom range of up to {@value #MAX_HOURLY_DAYS} days can be hourly too, optionally limited
	 * to an hour-of-day range (inclusive). Longer ranges ignore the hourly request.
	 */
	public Window window(Span span, LocalDate from, LocalDate to, LocalDate today, boolean hourly, int fromHour, int toHour) {
		int fh = Math.max(0, Math.min(23, fromHour)), th = Math.max(0, Math.min(23, toHour));
		if (th < fh) { fh = 0; th = 23; }
		switch (span == null ? Span.D7 : span) {
			case TODAY: return new Window(today, today, true, fh, th, zone);
			case D30: return new Window(today.minusDays(29), today, false, zone);
			case CUSTOM:
				if (from != null && to != null && !to.isBefore(from)) {
					LocalDate end = to.isAfter(today) ? today : to;
					LocalDate begin = from;
					if (ChronoUnit.DAYS.between(begin, end) >= MAX_DAYS) begin = end.minusDays(MAX_DAYS - 1L);
					if (!begin.isAfter(end)) {
						boolean h = hourly && ChronoUnit.DAYS.between(begin, end) < MAX_HOURLY_DAYS;
						return h ? new Window(begin, end, true, fh, th, zone) : new Window(begin, end, false, zone);
					}
				}
				return new Window(today.minusDays(6), today, false, zone);
			default: return new Window(today.minusDays(6), today, false, zone);
		}
	}

	public Report report(Span span, LocalDate from, LocalDate to, Dimension groupBy, Dimension filterField,
			boolean include, Set<String> values, LocalDate today) {
		return report(span, from, to, groupBy, filterField, include, values, today, false, 0, 23);
	}

	public Report report(Span span, LocalDate from, LocalDate to, Dimension groupBy, Dimension filterField,
			boolean include, Set<String> values, LocalDate today, boolean hourly, int fromHour, int toHour) {
		Window w = window(span, from, to, today, hourly, fromHour, toHour);
		List<Object[]> rows = repository.findActivity(w.startDate(), w.endDate());
		int n = w.buckets();

		Map<String, long[]> groups = new LinkedHashMap<>();
		Map<String, Long> chan = new HashMap<>(), loc = new HashMap<>(), optionCounts = new HashMap<>();
		long total = 0, failed = 0;

		for (Object[] r : rows) {
			int b = w.bucketOf((Date) r[0]);
			if (b < 0) continue;
			String event = key(Dimension.EVENT, (String) r[1]);
			String channel = key(Dimension.CHANNEL, (String) r[2]);
			String location = key(Dimension.LOCATION, (String) r[3]);
			boolean success = r[4] == null || (Boolean) r[4];

			String filterKey = filterField == Dimension.EVENT ? event : filterField == Dimension.CHANNEL ? channel : location;
			optionCounts.merge(filterKey, 1L, Long::sum);
			if (!values.isEmpty() && include != values.contains(filterKey)) continue;

			String groupKey = groupBy == Dimension.EVENT ? event : groupBy == Dimension.CHANNEL ? channel : location;
			groups.computeIfAbsent(groupKey, k -> new long[n])[b]++;
			total++;
			if (!success) failed++;
			chan.merge(channel, 1L, Long::sum);
			loc.merge(location, 1L, Long::sum);
		}

		return new Report(spanName(span), w.fromDate.toString(), w.toDate.toString(), w.hourly, w.fromHour, w.toHour,
				w.labels, w.starts, w.ends,
				series(groups, groupBy, n), total, failed, top(chan, Dimension.CHANNEL), top(loc, Dimension.LOCATION),
				options(filterField, optionCounts, values));
	}

	/** Login (or any action) counts for each of the last 24 hours, oldest first. Used for the dashboard sparkline. */
	public long[] rollingHourly(String action, Date now) {
		long[] out = new long[24];
		long start = now.getTime() - 24L * 3600 * 1000;
		for (Object[] r : repository.findActivity(new Date(start), new Date(now.getTime() + 1))) {
			if (!action.equals(r[1])) continue;
			int idx = (int) ((((Date) r[0]).getTime() - start) / (3600L * 1000));
			if (idx >= 0 && idx < 24) out[idx]++;
		}
		return out;
	}

	// ----------------------------------------------------------------- helpers

	private static String spanName(Span s) {
		return s == null ? "7d" : s == Span.TODAY ? "today" : s == Span.D30 ? "30d" : s == Span.CUSTOM ? "custom" : "7d";
	}

	static String key(Dimension d, String raw) {
		if (raw == null || raw.isBlank()) return UNKNOWN;
		if (d == Dimension.CHANNEL) {
			AuditChannel c = AuditChannel.of(raw);
			return c == null ? UNKNOWN : c.name();
		}
		return raw.trim();
	}

	static String label(Dimension d, String key) {
		if (OTHER.equals(key)) return "Other";
		if (UNKNOWN.equals(key)) return "Unknown";
		if (d == Dimension.CHANNEL) {
			AuditChannel c = AuditChannel.of(key);
			return c == null ? key : c.getLabel();
		}
		if (d == Dimension.EVENT) {
			String s = key.replace('_', ' ').toLowerCase(Locale.ROOT);
			return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
		}
		return key;
	}

	private List<Series> series(Map<String, long[]> groups, Dimension d, int n) {
		List<Map.Entry<String, long[]>> sorted = new ArrayList<>(groups.entrySet());
		sorted.sort(Comparator.comparingLong((Map.Entry<String, long[]> e) -> sum(e.getValue())).reversed()
				.thenComparing(Map.Entry::getKey));
		List<Series> out = new ArrayList<>();
		long[] other = new long[n];
		boolean fold = sorted.size() > MAX_SERIES;
		for (int i = 0; i < sorted.size(); i++) {
			Map.Entry<String, long[]> e = sorted.get(i);
			if (fold && i >= MAX_SERIES - 1) {
				for (int b = 0; b < n; b++) other[b] += e.getValue()[b];
			} else {
				out.add(new Series(e.getKey(), label(d, e.getKey()), sum(e.getValue()), e.getValue()));
			}
		}
		if (fold) out.add(new Series(OTHER, "Other", sum(other), other));
		return out;
	}

	private Top top(Map<String, Long> counts, Dimension d) {
		return counts.entrySet().stream().max(Map.Entry.<String, Long>comparingByValue().thenComparing(Map.Entry.<String, Long>comparingByKey()))
				.map(e -> new Top(label(d, e.getKey()), e.getValue())).orElse(null);
	}

	/* Values offered in the filter chips: every channel, otherwise the most frequent values in range plus any already selected. */
	private List<Option> options(Dimension field, Map<String, Long> counts, Set<String> selected) {
		List<Option> out = new ArrayList<>();
		if (field == Dimension.CHANNEL) {
			for (AuditChannel c : AuditChannel.values()) out.add(new Option(c.name(), c.getLabel()));
			return out;
		}
		counts.entrySet().stream()
				.sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.<String, Long>comparingByKey()))
				.limit(MAX_OPTIONS).forEach(e -> out.add(new Option(e.getKey(), label(field, e.getKey()))));
		for (String s : selected) {
			if (out.stream().noneMatch(o -> o.key().equals(s))) out.add(new Option(s, label(field, s)));
		}
		return out;
	}

	private static long sum(long[] a) {
		long s = 0;
		for (long v : a) s += v;
		return s;
	}
}
