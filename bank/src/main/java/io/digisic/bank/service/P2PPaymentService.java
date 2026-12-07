package io.digisic.bank.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.digisic.bank.model.Account;
import io.digisic.bank.model.AccountTransaction;
import io.digisic.bank.model.Notification;
import io.digisic.bank.model.P2PPayment;
import io.digisic.bank.model.TransactionType;
import io.digisic.bank.model.enums.NotificationType;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.repository.NotificationRepository;
import io.digisic.bank.repository.P2PPaymentRepository;
import io.digisic.bank.util.Constants;

/*
 * Person-to-person ("Send Money") payments between Digital Bank customers.
 */
@Service
public class P2PPaymentService implements UserDataCleanup {

	private static final Logger LOG = LoggerFactory.getLogger(P2PPaymentService.class);

	public static final BigDecimal MAX_PER_PAYMENT = new BigDecimal("2500.00");
	public static final BigDecimal MAX_PER_DAY = new BigDecimal("5000.00");
	public static final int MAX_MEMO_LENGTH = 140;

	private static final Pattern AMOUNT_FORMAT = Pattern.compile("^-?\\d+(\\.\\d+)?$");
	private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}]");
	private static final String REF_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
	private static final SecureRandom RANDOM = new SecureRandom();

	@Autowired
	private P2PPaymentRepository paymentRepository;

	@Autowired
	private NotificationRepository notificationRepository;

	@Autowired
	private AccountService accountService;

	@Autowired
	private AuditService auditService;

	/** Raised when a payment request fails validation; the message is safe to show to the user. */
	public static class P2PValidationException extends RuntimeException {
		private static final long serialVersionUID = 1L;
		public P2PValidationException(String message) { super(message); }
	}

	/** A validated (not yet executed) payment. */
	public static class PaymentDraft {
		private final Account fromAccount;
		private final Account toAccount;
		private final Users recipient;
		private final BigDecimal amount;
		private final String memo;

		PaymentDraft(Account fromAccount, Account toAccount, Users recipient, BigDecimal amount, String memo) {
			this.fromAccount = fromAccount;
			this.toAccount = toAccount;
			this.recipient = recipient;
			this.amount = amount;
			this.memo = memo;
		}

		public Account getFromAccount() { return fromAccount; }
		public Users getRecipient() { return recipient; }
		public Account getToAccount() { return toAccount; }
		public BigDecimal getAmount() { return amount; }
		public String getMemo() { return memo; }
		public String getRecipientDisplay() { return displayName(recipient); }
	}

	/** Returns accounts the user may send from (checking first, then savings). */
	public List<Account> getFundingAccounts(Users user) {
		List<Account> accounts = new ArrayList<>(accountService.getCheckingAccounts(user));
		accounts.addAll(accountService.getSavingsAccounts(user));
		return accounts;
	}

	/** Amount still available under the daily limit for the sender today. */
	public BigDecimal getRemainingDailyLimit(Users sender) {
		BigDecimal remaining = MAX_PER_DAY.subtract(sentToday(sender));
		return remaining.signum() < 0 ? BigDecimal.ZERO.setScale(2) : remaining.setScale(2, RoundingMode.HALF_UP);
	}

	public PaymentDraft validate(Users sender, Long fromAccountId, String recipientIdentifier, String amountText,
			String memoText) {

		Account fromAccount = null;
		if (fromAccountId != null) {
			for (Account a : getFundingAccounts(sender)) {
				if (a.getId().equals(fromAccountId)) {
					fromAccount = a;
					break;
				}
			}
		}
		if (fromAccount == null) {
			throw new P2PValidationException("Please choose one of your accounts to send from.");
		}

		Users recipient = findCustomer(recipientIdentifier);
		if (recipient == null) {
			throw new P2PValidationException("We couldn't find a Digital Bank customer with that email address. "
					+ "Please check it and try again.");
		}
		if (recipient.getId().equals(sender.getId())) {
			throw new P2PValidationException("You can't send money to yourself. To move money between your own "
					+ "accounts use Transfer Between Accounts.");
		}

		BigDecimal amount = parseAmount(amountText);
		if (amount.compareTo(MAX_PER_PAYMENT) > 0) {
			throw new P2PValidationException("The maximum for a single payment is " + money(MAX_PER_PAYMENT) + ".");
		}

		BigDecimal remainingToday = getRemainingDailyLimit(sender);
		if (amount.compareTo(remainingToday) > 0) {
			throw new P2PValidationException("This payment would exceed your daily limit of " + money(MAX_PER_DAY)
					+ ". You can send up to " + money(remainingToday) + " more today.");
		}

		if (amount.compareTo(fromAccount.getCurrentBalance()) > 0) {
			throw new P2PValidationException("Insufficient funds: the payment amount (" + money(amount)
					+ ") is more than the available balance of " + fromAccount.getName() + " ("
					+ money(fromAccount.getCurrentBalance()) + ").");
		}

		String memo = normalizeMemo(memoText);

		Account toAccount = recipientAccount(recipient);
		if (toAccount == null) {
			throw new P2PValidationException("This customer can't receive payments yet because they don't have "
					+ "an open checking or savings account.");
		}

		return new PaymentDraft(fromAccount, toAccount, recipient, amount, memo);
	}

	/** Validates again (balances may have changed since review) and moves the money. */
	@Transactional
	public synchronized P2PPayment send(Users sender, Long fromAccountId, String recipientIdentifier,
			String amountText, String memoText) {

		PaymentDraft draft = validate(sender, fromAccountId, recipientIdentifier, amountText, memoText);

		String senderDisplay = displayName(sender);
		String recipientDisplay = draft.getRecipientDisplay();
		TransactionType type = accountService.getTransactionTypeByCode(Constants.ACCT_TRAN_TYPE_EFT_CODE);
		if (type == null) {
			type = accountService.getTransactionTypeByCode(Constants.ACCT_TRAN_TYPE_XFER_CODE);
		}
		Date now = new Date();
		String memoSuffix = draft.getMemo() == null ? "" : ": " + draft.getMemo();

		AccountTransaction debit = new AccountTransaction();
		debit.setAmount(draft.getAmount());
		debit.setTransactionDate(now);
		debit.setDescription(truncate("Sent to " + recipientDisplay + memoSuffix, 255));
		debit.setTransactionType(type);
		debit.setTransactionCategory(accountService.getTransactionCategoryByCode(Constants.ACCT_TRAN_CAT_MISC_CODE));
		accountService.debitTransaction(draft.getFromAccount(), debit);

		AccountTransaction credit = new AccountTransaction();
		credit.setAmount(draft.getAmount());
		credit.setTransactionDate(now);
		credit.setDescription(truncate("Received from " + senderDisplay + memoSuffix, 255));
		credit.setTransactionType(type);
		credit.setTransactionCategory(accountService.getTransactionCategoryByCode(Constants.ACCT_TRAN_CAT_INC_CODE));
		accountService.creditTransaction(draft.getToAccount(), credit);

		P2PPayment payment = new P2PPayment();
		payment.setReference(newReference());
		payment.setSenderUsername(sender.getUsername());
		payment.setSenderDisplay(senderDisplay);
		payment.setRecipientUsername(draft.getRecipient().getUsername());
		payment.setRecipientDisplay(recipientDisplay);
		payment.setAmount(draft.getAmount());
		payment.setMemo(draft.getMemo());
		payment.setCreatedAt(now);
		payment.setFromAccountId(draft.getFromAccount().getId());
		payment.setToAccountId(draft.getToAccount().getId());
		payment.setStatus(P2PPayment.STATUS_COMPLETED);
		payment = paymentRepository.save(payment);

		Notification notification = new Notification();
		notification.setUsers(draft.getRecipient());
		notification.setNotificationType(NotificationType.PAYMENT_RECEIVED);
		notification.setTimestamp(now);
		notification.setContent("You received " + money(draft.getAmount()) + " from " + senderDisplay);
		notification.setLink("/payments/history");
		notification.setRead(false);
		notificationRepository.save(notification);

		auditService.record(AuditService.P2P_TRANSFER, draft.getRecipient().getUsername(),
				"amount=" + draft.getAmount().toPlainString() + " ref=" + payment.getReference());

		LOG.debug("P2P payment {} completed", payment.getReference());
		return payment;
	}

	public List<P2PPayment> getHistory(Users user) {
		return paymentRepository.findBySenderUsernameOrRecipientUsernameOrderByCreatedAtDesc(user.getUsername(),
				user.getUsername());
	}

	/** Returns the payment only if the user is its sender or recipient. */
	public P2PPayment getPaymentForUser(Users user, String reference) {
		if (reference == null || reference.isBlank()) return null;
		P2PPayment p = paymentRepository.findByReference(reference.trim());
		if (p == null) return null;
		if (user.getUsername().equals(p.getSenderUsername()) || user.getUsername().equals(p.getRecipientUsername())) {
			return p;
		}
		return null;
	}

	@Override
	@Transactional
	public void deleteUserData(Users user) {
		int deleted = paymentRepository.deleteAllForUsername(user.getUsername());
		LOG.debug("Deleted {} P2P payment records", deleted);
	}

	/** Case-insensitive lookup by username or profile email. */
	public Users findCustomer(String identifier) {
		if (identifier == null || identifier.isBlank()) return null;
		String key = identifier.trim().toLowerCase(Locale.ROOT);
		List<Users> matches = paymentRepository.findUsersByLowerUsernameOrEmail(key);
		Users fallback = null;
		for (Users u : matches) {
			if (u.getUsername() != null && u.getUsername().toLowerCase(Locale.ROOT).equals(key)) return u;
			if (fallback == null) fallback = u;
		}
		return fallback;
	}

	public static BigDecimal parseAmount(String text) {
		String cleaned = text == null ? "" : text.trim().replace("$", "").replace(",", "").trim();
		if (cleaned.isEmpty()) {
			throw new P2PValidationException("Please enter an amount to send.");
		}
		if (!AMOUNT_FORMAT.matcher(cleaned).matches()) {
			throw new P2PValidationException("Please enter a valid amount, for example 25.00.");
		}
		BigDecimal amount = new BigDecimal(cleaned);
		if (amount.signum() <= 0) {
			throw new P2PValidationException("The amount must be greater than $0.00.");
		}
		if (amount.stripTrailingZeros().scale() > 2) {
			throw new P2PValidationException("The amount can have at most 2 decimal places.");
		}
		return amount.setScale(2, RoundingMode.UNNECESSARY);
	}

	static String normalizeMemo(String memoText) {
		if (memoText == null) return null;
		String memo = CONTROL_CHARS.matcher(memoText).replaceAll(" ").trim();
		if (memo.isEmpty()) return null;
		if (memo.length() > MAX_MEMO_LENGTH) {
			throw new P2PValidationException("The memo can be at most " + MAX_MEMO_LENGTH + " characters.");
		}
		return memo;
	}

	/** "Nancy S." style display name that avoids exposing full surnames. */
	public static String displayName(Users user) {
		if (user == null || user.getUserProfile() == null) return "Customer";
		String first = user.getUserProfile().getFirstName();
		String last = user.getUserProfile().getLastName();
		StringBuilder sb = new StringBuilder();
		if (first != null && !first.isBlank()) sb.append(first.trim());
		if (last != null && !last.isBlank()) {
			if (sb.length() > 0) sb.append(' ');
			sb.append(Character.toUpperCase(last.trim().charAt(0))).append('.');
		}
		return sb.length() == 0 ? "Customer" : sb.toString();
	}

	public static String money(BigDecimal amount) {
		return NumberFormat.getCurrencyInstance(Locale.US).format(amount);
	}

	private Account recipientAccount(Users recipient) {
		List<Account> checking = accountService.getCheckingAccounts(recipient);
		if (!checking.isEmpty()) return checking.get(0);
		List<Account> savings = accountService.getSavingsAccounts(recipient);
		return savings.isEmpty() ? null : savings.get(0);
	}

	private BigDecimal sentToday(Users sender) {
		Date startOfDay = Date.from(LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant());
		BigDecimal sum = paymentRepository.sumSentSince(sender.getUsername(), startOfDay, P2PPayment.STATUS_COMPLETED);
		return sum == null ? BigDecimal.ZERO : sum;
	}

	private String newReference() {
		String datePart = LocalDate.now().format(DateTimeFormatter.ofPattern("yyMMdd"));
		String ref;
		do {
			StringBuilder sb = new StringBuilder("P2P-").append(datePart).append('-');
			for (int i = 0; i < 6; i++) sb.append(REF_CHARS.charAt(RANDOM.nextInt(REF_CHARS.length())));
			ref = sb.toString();
		} while (paymentRepository.existsByReference(ref));
		return ref;
	}

	private static String truncate(String s, int max) {
		return s.length() <= max ? s : s.substring(0, max);
	}
}
