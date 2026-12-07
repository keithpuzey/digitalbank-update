package io.digisic.bank.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.digisic.bank.model.Account;
import io.digisic.bank.model.AccountTransaction;
import io.digisic.bank.model.TransactionDispute;
import io.digisic.bank.model.TransactionDispute.Reason;
import io.digisic.bank.model.TransactionDispute.Status;
import io.digisic.bank.model.UserProfile;
import io.digisic.bank.model.enums.NotificationType;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.repository.AccountTransactionRepository;
import io.digisic.bank.repository.TransactionDisputeRepository;
import io.digisic.bank.util.Constants;

/*
 * Customers dispute debit transactions; administrators refund or reject them.
 * A refund credits the disputed amount back to the original account.
 */
@Service
public class DisputeService implements UserDataCleanup {

	public static final int DISPUTE_WINDOW_DAYS = 120;
	public static final int MAX_DETAILS_LENGTH = 500;
	public static final int MAX_NOTE_LENGTH = 300;

	@Autowired private TransactionDisputeRepository disputeRepository;
	@Autowired private AccountTransactionRepository transactionRepository;
	@Autowired private AccountService accountService;
	@Autowired private UserService userService;
	@Autowired private AuditService auditService;
	@Autowired private NotificationService notificationService;

	public List<TransactionDispute> getDisputes(Users user) {
		return disputeRepository.findByUsernameOrderByCreatedDateDesc(user.getUsername());
	}

	/* Debits on the user's accounts in the dispute window that aren't already disputed, newest first. */
	public List<AccountTransaction> getDisputableTransactions(Users user) {
		Date cutoff = cutoff();
		List<AccountTransaction> result = new ArrayList<>();
		for (Account account : accountService.getAllAccountsUser(user)) {
			if (account.getAccountTransactionList() == null) continue;
			for (AccountTransaction t : account.getAccountTransactionList()) {
				if (isDisputableType(t) && !t.getTransactionDate().before(cutoff)
						&& !disputeRepository.existsByTransactionIdAndStatusNot(t.getId(), Status.WITHDRAWN)) {
					result.add(t);
				}
			}
		}
		result.sort(Comparator.comparing(AccountTransaction::getTransactionDate).reversed());
		return result;
	}

	@Transactional
	public TransactionDispute fileDispute(Users user, Long transactionId, String reasonRaw, String detailsRaw) {
		AccountTransaction t = transactionId == null ? null : transactionRepository.findById(transactionId).orElse(null);
		Account account = t == null ? null : t.getAccount();
		if (account == null || !isUsersAccount(user, account)) {
			throw new IllegalArgumentException("Please choose one of your transactions.");
		}
		if (!isDisputableType(t)) {
			throw new IllegalArgumentException("Only debits (money leaving your account) can be disputed. Transfers between your own accounts can't be disputed.");
		}
		if (t.getTransactionDate().before(cutoff())) {
			throw new IllegalArgumentException("Transactions can only be disputed within " + DISPUTE_WINDOW_DAYS + " days.");
		}
		if (disputeRepository.existsByTransactionIdAndStatusNot(t.getId(), Status.WITHDRAWN)) {
			throw new IllegalArgumentException("Transaction " + t.getTransactionNumber() + " has already been disputed.");
		}

		Reason reason;
		try {
			reason = Reason.valueOf(reasonRaw == null ? "" : reasonRaw.trim());
		} catch (IllegalArgumentException e) {
			throw new IllegalArgumentException("Please choose a reason for the dispute.");
		}
		String details = detailsRaw == null ? "" : detailsRaw.trim();
		if (details.length() > MAX_DETAILS_LENGTH) {
			throw new IllegalArgumentException("Details can be at most " + MAX_DETAILS_LENGTH + " characters.");
		}
		if (reason == Reason.OTHER && details.isEmpty()) {
			throw new IllegalArgumentException("Please describe the problem when the reason is \"Other\".");
		}

		TransactionDispute d = new TransactionDispute();
		d.setUsername(user.getUsername());
		d.setAccountId(account.getId());
		d.setAccountName(account.getName());
		d.setTransactionId(t.getId());
		d.setTransactionNumber(t.getTransactionNumber());
		d.setTransactionDate(t.getTransactionDate());
		d.setTransactionDescription(t.getDescription());
		d.setCategoryCode(t.getTransactionCategory() == null ? null : t.getTransactionCategory().getCode());
		d.setAmount(t.getAmount().abs());
		d.setReason(reason);
		d.setDetails(details.isEmpty() ? null : details);
		d.setStatus(Status.SUBMITTED);
		d.setCreatedDate(new Date());
		d = disputeRepository.save(d);

		auditService.record(AuditService.DISPUTE, "dispute:" + d.getId(),
				"Disputed transaction " + t.getTransactionNumber() + " ($" + d.getAmount() + "): " + reason.getLabel());
		return d;
	}

	@Transactional
	public TransactionDispute withdraw(Users user, Long disputeId) {
		TransactionDispute d = disputeId == null ? null
				: disputeRepository.findByIdAndUsername(disputeId, user.getUsername()).orElse(null);
		if (d == null) {
			throw new IllegalArgumentException("Dispute not found.");
		}
		if (!d.isOpen()) {
			throw new IllegalArgumentException("Only disputes that are still under review can be withdrawn.");
		}
		d.setStatus(Status.WITHDRAWN);
		d.setResolvedDate(new Date());
		d.setResolvedBy(user.getUsername());
		d.setResolutionNote("Withdrawn by customer");
		d = disputeRepository.save(d);
		auditService.record(AuditService.DISPUTE, "dispute:" + d.getId(), "Withdrew dispute of transaction " + d.getTransactionNumber());
		return d;
	}

	/* ---------- administration ---------- */

	public List<TransactionDispute> getOpenDisputes() {
		return disputeRepository.findByStatusOrderByCreatedDateAsc(Status.SUBMITTED);
	}

	public List<TransactionDispute> getRecentDecisions() {
		List<TransactionDispute> list = new ArrayList<>(disputeRepository.findTop25ByStatusNotOrderByResolvedDateDesc(Status.SUBMITTED));
		list.removeIf(d -> d.getStatus() == Status.WITHDRAWN);
		return list;
	}

	public long countOpen() {
		return disputeRepository.countByStatus(Status.SUBMITTED);
	}

	@Transactional
	public TransactionDispute refund(Long disputeId, String noteRaw, String admin) {
		TransactionDispute d = requireOpen(disputeId);
		Account account = accountService.getAccountById(d.getAccountId());
		if (account == null) {
			throw new IllegalStateException("The account for dispute #" + d.getId() + " no longer exists; it can only be rejected.");
		}
		String note = note(noteRaw);

		AccountTransaction credit = new AccountTransaction();
		credit.setAmount(d.getAmount());
		credit.setTransactionDate(new Date());
		credit.setDescription("Dispute refund - " + d.getTransactionDescription());
		if (d.getCategoryCode() != null) {
			credit.setTransactionCategory(accountService.getTransactionCategoryByCode(d.getCategoryCode()));
		}
		credit.setTransactionType(accountService.getTransactionTypeByCode(Constants.ACCT_TRAN_TYPE_REFUND_CODE));
		accountService.creditTransaction(account, credit);

		d.setStatus(Status.REFUNDED);
		d.setRefundTransactionNumber(credit.getTransactionNumber());
		resolve(d, note, admin);
		notifyCustomer(d, "Good news: your dispute of $" + String.format("%,.2f", d.getAmount()) + " at "
				+ d.getTransactionDescription() + " was approved and refunded to " + account.getName());
		auditService.record(admin, AuditService.DISPUTE, "dispute:" + d.getId(),
				"Refunded $" + d.getAmount() + " to account " + account.getAccountNumber() + " for " + d.getUsername(), true);
		return d;
	}

	@Transactional
	public TransactionDispute reject(Long disputeId, String noteRaw, String admin) {
		TransactionDispute d = requireOpen(disputeId);
		String note = note(noteRaw);
		if (note == null) {
			throw new IllegalArgumentException("Please add a note explaining why dispute #" + d.getId() + " is rejected.");
		}
		d.setStatus(Status.REJECTED);
		resolve(d, note, admin);
		notifyCustomer(d, "Your dispute of $" + String.format("%,.2f", d.getAmount()) + " at "
				+ d.getTransactionDescription() + " was not upheld: " + note);
		auditService.record(admin, AuditService.DISPUTE, "dispute:" + d.getId(),
				"Rejected dispute for " + d.getUsername() + ": " + note, true);
		return d;
	}

	public Map<String, String> customerNames(List<TransactionDispute> disputes) {
		Map<String, String> names = new LinkedHashMap<>();
		for (TransactionDispute d : disputes) {
			names.computeIfAbsent(d.getUsername(), u -> {
				Users user = userService.findByUsername(u);
				UserProfile p = user == null ? null : user.getUserProfile();
				return p == null ? u : (p.getFirstName() + " " + p.getLastName()).trim();
			});
		}
		return names;
	}

	@Override
	@Transactional
	public void deleteUserData(Users user) {
		disputeRepository.deleteByUsername(user.getUsername());
	}

	/* ---------- helpers ---------- */

	private TransactionDispute requireOpen(Long disputeId) {
		TransactionDispute d = disputeId == null ? null : disputeRepository.findById(disputeId).orElse(null);
		if (d == null) {
			throw new IllegalArgumentException("Dispute not found.");
		}
		if (!d.isOpen()) {
			throw new IllegalStateException("Dispute #" + d.getId() + " has already been " + d.getStatus().getLabel().toLowerCase() + ".");
		}
		return d;
	}

	private void notifyCustomer(TransactionDispute d, String content) {
		Users customer = userService.findByUsername(d.getUsername());
		if (customer != null) {
			notificationService.notify(customer, NotificationType.DISPUTE, content, "/disputes");
		}
	}

	private void resolve(TransactionDispute d, String note, String admin) {
		d.setResolvedDate(new Date());
		d.setResolvedBy(admin);
		d.setResolutionNote(note);
		disputeRepository.save(d);
	}

	private static String note(String raw) {
		String note = raw == null ? "" : raw.trim();
		if (note.length() > MAX_NOTE_LENGTH) {
			throw new IllegalArgumentException("Note can be at most " + MAX_NOTE_LENGTH + " characters.");
		}
		return note.isEmpty() ? null : note;
	}

	private boolean isUsersAccount(Users user, Account account) {
		Long id = user.getId();
		return (account.getOwner() != null && id.equals(account.getOwner().getId()))
				|| (account.getCoowner() != null && id.equals(account.getCoowner().getId()));
	}

	static boolean isDisputableType(AccountTransaction t) {
		return t.getAmount() != null && t.getAmount().signum() < 0 && t.getTransactionDate() != null
				&& (t.getTransactionType() == null || !Constants.ACCT_TRAN_TYPE_XFER_CODE.equals(t.getTransactionType().getCode()));
	}

	/* Type and age check only (no lookup of existing disputes); used to show "Dispute" links. */
	public boolean isEligible(AccountTransaction t) {
		return isDisputableType(t) && !t.getTransactionDate().before(cutoff());
	}

	private static Date cutoff() {
		return Date.from(LocalDate.now().minusDays(DISPUTE_WINDOW_DAYS).atStartOfDay(ZoneId.systemDefault()).toInstant());
	}
}
