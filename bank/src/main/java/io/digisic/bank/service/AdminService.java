package io.digisic.bank.service;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import io.digisic.bank.model.Account;
import io.digisic.bank.model.AccountTransaction;
import io.digisic.bank.model.TransactionDispute;
import io.digisic.bank.model.TransactionType;
import io.digisic.bank.model.UserProfile;
import io.digisic.bank.model.security.Role;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.repository.AccountRepository;
import io.digisic.bank.repository.AdminTransactionRepository;
import io.digisic.bank.repository.TransactionDisputeRepository;
import io.digisic.bank.util.Constants;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

/*
 * Back-office queries and actions for the admin UI.
 */
@Service
public class AdminService {

	/** Transactions at or above this absolute amount are flagged for review. */
	public static final BigDecimal LARGE_TRANSACTION = new BigDecimal("5000");
	private static final Set<String> OVERDRAFT_CODES = Set.of(
			Constants.ACCT_TRAN_TYPE_OVERDRAFT_CODE, Constants.ACCT_TRAN_TYPE_OVERDRAFT_FEE_CODE);
	private static final long DAY_MS = 24L * 60 * 60 * 1000;

	@Autowired private UserService userService;
	@Autowired private AccountRepository accountRepository;
	@Autowired private AdminTransactionRepository transactionRepository;
	@Autowired private AuditService auditService;
	@Autowired private AuditActivityService auditActivity;
	@Autowired private TransactionDisputeRepository disputeRepository;

	private final SecureRandom random = new SecureRandom();

	/** Filter for the transaction monitor; null/blank fields are ignored. */
	public static class TransactionFilter {
		public String q;
		public String type;
		public BigDecimal min;
		public BigDecimal max;
		public LocalDate from;
		public LocalDate to;
		public boolean flagged;
		public Long userId;
	}

	public static class CustomerRow {
		public final Users user;
		public final int accounts;
		public final BigDecimal balance;
		CustomerRow(Users user, int accounts, BigDecimal balance) {
			this.user = user; this.accounts = accounts; this.balance = balance;
		}
		public Users getUser() { return user; }
		public int getAccounts() { return accounts; }
		public BigDecimal getBalance() { return balance; }
	}

	// ---------------------------------------------------------------- customers

	public List<Users> searchCustomers(String q, String status) {
		String needle = q == null ? "" : q.trim().toLowerCase();
		return userService.findUserList().stream()
				.filter(u -> needle.isEmpty() || matches(u, needle))
				.filter(u -> matchesStatus(u, status))
				.sorted(Comparator.comparing((Users u) -> profile(u).getLastName() == null ? "" : profile(u).getLastName().toLowerCase())
						.thenComparing(Users::getUsername))
				.collect(Collectors.toList());
	}

	public List<CustomerRow> customerRows(List<Users> users) {
		List<CustomerRow> rows = new ArrayList<>();
		for (Users u : users) {
			List<Account> accts = accountsOf(u);
			rows.add(new CustomerRow(u, accts.size(), depositBalance(accts)));
		}
		return rows;
	}

	public List<Account> accountsOf(Users user) {
		Map<Long, Account> byId = new LinkedHashMap<>();
		accountRepository.findByOwner(user).forEach(a -> byId.put(a.getId(), a));
		accountRepository.findByCoowner(user).forEach(a -> byId.put(a.getId(), a));
		return new ArrayList<>(byId.values());
	}

	public static String status(Users u) {
		if (!u.isEnabled()) return "DISABLED";
		if (!u.isAccountNonLocked()) return "LOCKED";
		return "ACTIVE";
	}

	/** Template helper for {@link #status(Users)}. */
	public String statusOf(Users u) {
		return status(u);
	}

	public boolean isAdmin(Users u) {
		return userService.hasRole(u, Role.ROLE_ADMIN);
	}

	public void setLocked(Users actor, Users target, boolean locked) {
		requireNotSelf(actor, target, "lock your own account");
		userService.unlockUser(target, !locked);
		auditService.record(locked ? AuditService.ADMIN_LOCK_USER : AuditService.ADMIN_UNLOCK_USER,
				target.getUsername(), null);
	}

	public void setEnabled(Users actor, Users target, boolean enabled) {
		requireNotSelf(actor, target, "disable your own account");
		userService.enableUser(target, enabled);
		auditService.record(enabled ? AuditService.ADMIN_UNLOCK_USER : AuditService.ADMIN_LOCK_USER,
				target.getUsername(), enabled ? "enabled" : "disabled");
	}

	/** Sets a random temporary password and returns it so the admin can share it. */
	public String resetPassword(Users target) {
		String temp = randomFrom("ABCDEFGHJKLMNPQRSTUVWXYZ", 2) + randomFrom("abcdefghijkmnpqrstuvwxyz", 4)
				+ randomFrom("23456789", 3) + "!";
		userService.changePassword(target, temp);
		userService.unlockUser(target, true);
		auditService.record(AuditService.ADMIN_RESET_PASS, target.getUsername(), null);
		return temp;
	}

	public void setAdminRole(Users actor, Users target, boolean grant) {
		requireNotSelf(actor, target, "change your own admin role");
		boolean has = isAdmin(target);
		if (grant && !has) {
			userService.addRole(target, Role.ROLE_ADMIN);
		} else if (!grant && has) {
			long admins = userService.findUserList().stream().filter(this::isAdmin).count();
			if (admins <= 1) throw new IllegalStateException("At least one administrator is required.");
			userService.removeRole(target, Role.ROLE_ADMIN);
		} else {
			return;
		}
		auditService.record(AuditService.ADMIN_ROLE_CHANGE, target.getUsername(),
				(grant ? "granted " : "revoked ") + Role.ROLE_ADMIN);
	}

	// ------------------------------------------------------------- transactions

	public Page<AccountTransaction> searchTransactions(TransactionFilter f, int page, int size) {
		return transactionRepository.findAll(spec(f),
				PageRequest.of(Math.max(page, 0), size, Sort.by(Sort.Direction.DESC, "transactionDate", "id")));
	}

	public List<AccountTransaction> recentTransactions(TransactionFilter f, int size) {
		return searchTransactions(f, 0, size).getContent();
	}

	public static boolean isLarge(AccountTransaction t) {
		return t.getAmount() != null && t.getAmount().abs().compareTo(LARGE_TRANSACTION) >= 0;
	}

	public static boolean isOverdraft(AccountTransaction t) {
		TransactionType type = t.getTransactionType();
		return type != null && OVERDRAFT_CODES.contains(type.getCode());
	}

	private Specification<AccountTransaction> spec(TransactionFilter f) {
		return (root, query, cb) -> {
			List<Predicate> p = new ArrayList<>();
			Join<Object, Object> account = root.join("account", JoinType.LEFT);
			Join<Object, Object> owner = account.join("owner", JoinType.LEFT);
			Join<Object, Object> type = root.join("transactionType", JoinType.LEFT);

			if (f.userId != null) p.add(cb.equal(owner.get("id"), f.userId));
			if (f.q != null && !f.q.isBlank()) {
				String like = "%" + f.q.trim().toLowerCase() + "%";
				Join<Object, Object> profile = owner.join("userProfile", JoinType.LEFT);
				p.add(cb.or(
						cb.like(cb.lower(root.get("description")), like),
						cb.like(cb.lower(owner.get("username")), like),
						cb.like(cb.lower(profile.get("firstName")), like),
						cb.like(cb.lower(profile.get("lastName")), like)));
			}
			if (f.type != null && !f.type.isBlank()) p.add(cb.equal(type.get("code"), f.type));
			if (f.min != null) p.add(cb.ge(cb.abs(root.get("amount")), f.min));
			if (f.max != null) p.add(cb.le(cb.abs(root.get("amount")), f.max));
			if (f.from != null) p.add(cb.greaterThanOrEqualTo(root.get("transactionDate"), toDate(f.from)));
			if (f.to != null) p.add(cb.lessThan(root.get("transactionDate"), toDate(f.to.plusDays(1))));
			if (f.flagged) p.add(cb.or(cb.ge(cb.abs(root.get("amount")), LARGE_TRANSACTION),
					type.get("code").in(OVERDRAFT_CODES)));
			return cb.and(p.toArray(new Predicate[0]));
		};
	}

	// ---------------------------------------------------------------- dashboard

	public Map<String, Object> dashboard() {
		Map<String, Object> m = new HashMap<>();
		Date now = new Date();
		Date dayAgo = new Date(now.getTime() - DAY_MS);

		List<Users> users = userService.findUserList();
		m.put("customerCount", users.stream().filter(u -> !isAdmin(u)).count());
		m.put("restrictedCount", users.stream().filter(u -> !"ACTIVE".equals(status(u))).count());

		List<Account> accounts = accountRepository.findAll();
		m.put("accountCount", accounts.size());
		m.put("depositTotal", depositBalance(accounts));
		m.put("loanTotal", accounts.stream().filter(a -> "LON".equals(category(a)))
				.map(a -> a.getCurrentBalance() == null ? BigDecimal.ZERO : a.getCurrentBalance().abs())
				.reduce(BigDecimal.ZERO, BigDecimal::add));

		TransactionFilter last24 = new TransactionFilter();
		last24.from = LocalDate.now().minusDays(1);
		List<AccountTransaction> recent = transactionRepository.findAll(spec(last24)).stream()
				.filter(t -> t.getTransactionDate() != null && !t.getTransactionDate().before(dayAgo))
				.collect(Collectors.toList());
		m.put("txnCount24h", recent.size());
		m.put("txnVolume24h", recent.stream().map(t -> t.getAmount().abs()).reduce(BigDecimal.ZERO, BigDecimal::add));

		TransactionFilter flagged = new TransactionFilter();
		flagged.flagged = true;
		flagged.from = LocalDate.now().minusDays(7);
		m.put("flaggedCount7d", transactionRepository.count(spec(flagged)));
		m.put("flaggedRecent", recentTransactions(flagged, 8));

		m.put("logins24h", auditService.countSince(AuditService.LOGIN_SUCCESS, dayAgo));
		m.put("failedLogins24h", auditService.countSince(AuditService.LOGIN_FAILURE, dayAgo));
		Map<String, Long> loginsByChannel = new java.util.LinkedHashMap<>();
		for (io.digisic.bank.model.AuditChannel c : new io.digisic.bank.model.AuditChannel[] {
				io.digisic.bank.model.AuditChannel.WEB, io.digisic.bank.model.AuditChannel.ANDROID,
				io.digisic.bank.model.AuditChannel.IOS, io.digisic.bank.model.AuditChannel.WINDOWS, io.digisic.bank.model.AuditChannel.API }) {
			loginsByChannel.put(c.getLabel(), auditService.countSince(AuditService.LOGIN_SUCCESS, c, dayAgo));
		}
		m.put("logins24hByChannel", loginsByChannel);
		m.put("recentAudit", auditService.search(null, null, null, 0, 8).getContent());
		m.put("openDisputes", disputeRepository.countByStatus(TransactionDispute.Status.SUBMITTED));
		m.put("audit24h", auditService.countAllSince(dayAgo));
		m.put("auditFailed24h", auditService.countFailedSince(dayAgo));
		m.put("loginSparkline", Arrays.stream(auditActivity.rollingHourly(AuditService.LOGIN_SUCCESS, now)).boxed().collect(Collectors.toList()));
		m.putAll(dailyVolume(14));
		return m;
	}

	/** Credits and debits per bucket (hour or day) for the dashboard's transaction volume chart. */
	public Map<String, Object> volume(AuditActivityService.Window w) {
		TransactionFilter f = new TransactionFilter();
		f.from = w.fromDate;
		f.to = w.toDate;
		int n = w.buckets();
		BigDecimal[] credits = new BigDecimal[n], debits = new BigDecimal[n];
		Arrays.fill(credits, BigDecimal.ZERO);
		Arrays.fill(debits, BigDecimal.ZERO);
		for (AccountTransaction t : transactionRepository.findAll(spec(f))) {
			if (t.getAmount() == null) continue;
			int b = w.bucketOf(t.getTransactionDate());
			if (b < 0) continue;
			if (t.getAmount().signum() >= 0) credits[b] = credits[b].add(t.getAmount());
			else debits[b] = debits[b].add(t.getAmount().abs());
		}
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("labels", w.labels);
		m.put("credits", Arrays.asList(credits));
		m.put("debits", Arrays.asList(debits));
		m.put("hourly", w.hourly);
		m.put("fromHour", w.fromHour);
		m.put("toHour", w.toHour);
		m.put("from", w.fromDate.toString());
		m.put("to", w.toDate.toString());
		return m;
	}

	/** Credits and debits per day for the dashboard chart. */
	private Map<String, Object> dailyVolume(int days) {
		LocalDate start = LocalDate.now().minusDays(days - 1L);
		TransactionFilter f = new TransactionFilter();
		f.from = start;
		Map<LocalDate, BigDecimal[]> byDay = new TreeMap<>();
		for (int i = 0; i < days; i++) byDay.put(start.plusDays(i), new BigDecimal[] { BigDecimal.ZERO, BigDecimal.ZERO });
		for (AccountTransaction t : transactionRepository.findAll(spec(f))) {
			if (t.getTransactionDate() == null || t.getAmount() == null) continue;
			LocalDate d = t.getTransactionDate().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
			BigDecimal[] sums = byDay.get(d);
			if (sums == null) continue;
			if (t.getAmount().signum() >= 0) sums[0] = sums[0].add(t.getAmount());
			else sums[1] = sums[1].add(t.getAmount().abs());
		}
		List<String> labels = new ArrayList<>();
		List<BigDecimal> credits = new ArrayList<>();
		List<BigDecimal> debits = new ArrayList<>();
		byDay.forEach((d, s) -> {
			labels.add(d.getMonthValue() + "/" + d.getDayOfMonth());
			credits.add(s[0]);
			debits.add(s[1]);
		});
		return Map.of("chartLabels", labels, "chartCredits", credits, "chartDebits", debits);
	}

	// ------------------------------------------------------------------ helpers

	/** Template helper: "••••1234". */
	public String maskAccount(Long accountNumber) {
		if (accountNumber == null) return "";
		String s = accountNumber.toString();
		return "\u2022\u2022\u2022\u2022" + (s.length() > 4 ? s.substring(s.length() - 4) : s);
	}
	private static BigDecimal depositBalance(List<Account> accounts) {
		return accounts.stream()
				.filter(a -> "CHK".equals(category(a)) || "SAV".equals(category(a)))
				.map(a -> a.getCurrentBalance() == null ? BigDecimal.ZERO : a.getCurrentBalance())
				.reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	private static String category(Account a) {
		return a.getAccountType() == null ? null : a.getAccountType().getCategory();
	}

	private static UserProfile profile(Users u) {
		return u.getUserProfile() == null ? new UserProfile() : u.getUserProfile();
	}

	private static boolean matches(Users u, String needle) {
		UserProfile p = profile(u);
		return contains(u.getUsername(), needle) || contains(p.getFirstName(), needle)
				|| contains(p.getLastName(), needle)
				|| contains((p.getFirstName() + " " + p.getLastName()), needle);
	}

	private static boolean matchesStatus(Users u, String status) {
		return status == null || status.isBlank() || status.equalsIgnoreCase(status(u));
	}

	private static boolean contains(String value, String needle) {
		return value != null && value.toLowerCase().contains(needle);
	}

	private static void requireNotSelf(Users actor, Users target, String what) {
		if (actor.getId().equals(target.getId())) throw new IllegalStateException("You cannot " + what + ".");
	}

	private String randomFrom(String alphabet, int n) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < n; i++) sb.append(alphabet.charAt(random.nextInt(alphabet.length())));
		return sb.toString();
	}

	private static Date toDate(LocalDate d) {
		return Date.from(d.atStartOfDay(ZoneId.systemDefault()).toInstant());
	}
}
