package io.digisic.bank.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.digisic.bank.model.Notification;
import io.digisic.bank.model.enums.NotificationType;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.repository.NotificationRepository;

/*
 * In-app notifications shown under the header bell and on /notifications.
 * Links are in-app paths (relative to the context path) and are validated before redirecting.
 */
@Service
public class NotificationService {

	public static final int MAX_CONTENT_LENGTH = 255;

	private static final DateTimeFormatter DAY_LABEL = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.US);
	private static final DateTimeFormatter OLDER_LABEL = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US);

	@Autowired
	private NotificationRepository repository;

	@Transactional
	public Notification notify(Users user, NotificationType type, String content, String link) {
		return notify(user, type, content, link, new Date(), false);
	}

	@Transactional
	public Notification notify(Users user, NotificationType type, String content, String link, Date when, boolean read) {
		Notification n = new Notification();
		n.setUsers(user);
		n.setNotificationType(type);
		n.setContent(content.length() > MAX_CONTENT_LENGTH ? content.substring(0, MAX_CONTENT_LENGTH - 1) + "…" : content);
		n.setLink(isSafeLink(link) ? link : null);
		n.setTimestamp(when);
		n.setRead(read);
		return repository.save(n);
	}

	public List<Notification> recent(Users user) {
		return repository.findTop8ByUsersOrderByTimestampDescIdDesc(user);
	}

	public List<Notification> all(Users user) {
		return repository.findByUsersOrderByTimestampDescIdDesc(user);
	}

	public long unreadCount(Users user) {
		return repository.countUnread(user);
	}

	public boolean hasAny(Users user) {
		return repository.countByUsers(user) > 0;
	}

	/* Marks the notification read and returns it, or null if it isn't the user's. */
	@Transactional
	public Notification open(Users user, Long id) {
		Notification n = id == null ? null : repository.findByIdAndUsers(id, user).orElse(null);
		if (n != null && !n.isRead()) {
			n.setRead(true);
			repository.save(n);
		}
		return n;
	}

	@Transactional
	public boolean setRead(Users user, Long id, boolean read) {
		Notification n = id == null ? null : repository.findByIdAndUsers(id, user).orElse(null);
		if (n == null) return false;
		n.setRead(read);
		repository.save(n);
		return true;
	}

	@Transactional
	public int markAllRead(Users user) {
		int changed = 0;
		for (Notification n : repository.findByUsersOrderByTimestampDescIdDesc(user)) {
			if (!n.isRead()) {
				n.setRead(true);
				repository.save(n);
				changed++;
			}
		}
		return changed;
	}

	@Transactional
	public boolean delete(Users user, Long id) {
		Notification n = id == null ? null : repository.findByIdAndUsers(id, user).orElse(null);
		if (n == null) return false;
		// Keep the user's in-memory collection in step so the cascade doesn't re-save it.
		user.getNotifications().removeIf(x -> n.getId().equals(x.getId()));
		repository.delete(n);
		return true;
	}

	@Transactional
	public int clearRead(Users user) {
		int removed = 0;
		for (Notification n : repository.findByUsersOrderByTimestampDescIdDesc(user)) {
			if (n.isRead()) {
				user.getNotifications().removeIf(x -> n.getId().equals(x.getId()));
				repository.delete(n);
				removed++;
			}
		}
		return removed;
	}

	/* Groups notifications (already newest first) under "Today", "Yesterday", a weekday or a date. */
	public Map<String, List<Notification>> groupByDay(List<Notification> notifications) {
		Map<String, List<Notification>> groups = new LinkedHashMap<>();
		LocalDate today = LocalDate.now();
		for (Notification n : notifications) {
			LocalDate d = n.getTimestamp() == null ? today
					: n.getTimestamp().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
			String label;
			if (d.equals(today)) label = "Today";
			else if (d.equals(today.minusDays(1))) label = "Yesterday";
			else if (d.isAfter(today.minusDays(7))) label = d.format(DAY_LABEL);
			else label = d.format(OLDER_LABEL);
			groups.computeIfAbsent(label, k -> new java.util.ArrayList<>()).add(n);
		}
		return groups;
	}

	/* "Just now", "5 min ago", "3 hr ago", "Yesterday", "4 days ago", or a date. Used by templates. */
	public String ago(Date when) {
		if (when == null) return "";
		Duration d = Duration.between(when.toInstant(), new Date().toInstant());
		long minutes = d.toMinutes();
		if (minutes < 1) return "Just now";
		if (minutes < 60) return minutes + " min ago";
		long hours = d.toHours();
		if (hours < 24) return hours + " hr ago";
		LocalDate day = when.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
		LocalDate today = LocalDate.now();
		if (day.equals(today.minusDays(1))) return "Yesterday";
		long days = java.time.temporal.ChronoUnit.DAYS.between(day, today);
		if (days < 7) return days + " days ago";
		return day.format(day.getYear() == today.getYear() ? DateTimeFormatter.ofPattern("MMM d", Locale.US) : OLDER_LABEL);
	}

	/* Only in-app absolute paths: "/billpay" yes; "//evil.com", "http://…" or "javascript:" no. */
	public static boolean isSafeLink(String link) {
		return link != null && link.startsWith("/") && !link.startsWith("//") && !link.contains("\\")
				&& link.length() <= 200 && !link.contains("://");
	}
}
