package io.digisic.bank.service;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import io.digisic.bank.model.Account;
import io.digisic.bank.model.DebitCard;
import io.digisic.bank.model.UserProfile;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.repository.DebitCardRepository;
/*
- Debit card issuing and card controls. All operations verify that the card
- belongs to the user and is linked to one of the user's checking accounts.
*/
@Service
@Transactional
public class CardService implements UserDataCleanup {
public static final BigDecimal MAX_SPEND_LIMIT = new BigDecimal("10000");
public static final BigDecimal MAX_ATM_LIMIT   = new BigDecimal("2000");
public static final BigDecimal DEFAULT_SPEND_LIMIT = new BigDecimal("2500.00");
public static final BigDecimal DEFAULT_ATM_LIMIT   = new BigDecimal("500.00");
private static final List LIVE_STATUSES = Arrays.asList(DebitCard.STATUS_ACTIVE, DebitCard.STATUS_FROZEN);
private static final SecureRandom RANDOM = new SecureRandom();
@Autowired
private DebitCardRepository cardRepository;
@Autowired
private AccountService accountService;
@Autowired
private AuditService auditService;
/** Issues one card for every checking account of the user that has no live card. Idempotent. */
public List<DebitCard> issueMissingCards(Users user) {
List issued = new ArrayList<>();
for (Account account : accountService.getCheckingAccounts(user)) {
if (cardRepository.findByUsernameAndAccountIdAndStatusIn(user.getUsername(), account.getId(), LIVE_STATUSES).isEmpty()) {
DebitCard card = newCard(user, account.getId(), null);
issued.add(card);
auditService.record(AuditService.CARD_CONTROL, card.getMaskedNumber(),
"Card issued for checking account ending " + lastFour(account.getAccountNumber()));
}
}
return issued;
}
/** Cards linked to the user's current checking accounts: live cards first, newest first. */
public List<DebitCard> getCards(Users user) {
Set ids = checkingAccounts(user).keySet();
return cardRepository.findByUsernameOrderByCreatedDateDesc(user.getUsername()).stream()
.filter(c -> ids.contains(c.getAccountId()))
.sorted(Comparator.comparing((DebitCard c) -> !c.isLive()))
.collect(Collectors.toList());
}
public Map<Long, Account> checkingAccounts(Users user) {
Map<Long, Account> map = new LinkedHashMap<>();
for (Account a : accountService.getCheckingAccounts(user)) map.put(a.getId(), a);
return map;
}
/** Returns the card only if it belongs to the user and is linked to one of the user's checking accounts. */
public DebitCard getOwnedCard(Users user, Long cardId) {
if (cardId == null) return null;
DebitCard card = cardRepository.findById(cardId).orElse(null);
if (card == null || !Objects.equals(card.getUsername(), user.getUsername())) return null;
if (!checkingAccounts(user).containsKey(card.getAccountId())) return null;
return card;
}
public DebitCard freeze(Users user, Long cardId) {
DebitCard card = requireOwned(user, cardId);
if (!card.isActive()) throw new IllegalStateException("Only an active card can be frozen.");
card.setStatus(DebitCard.STATUS_FROZEN);
card.setStatusChangedDate(new Date());
cardRepository.save(card);
auditService.record(AuditService.CARD_CONTROL, card.getMaskedNumber(), "Card frozen");
return card;
}
public DebitCard unfreeze(Users user, Long cardId) {
DebitCard card = requireOwned(user, cardId);
if (!card.isFrozen()) throw new IllegalStateException("Only a frozen card can be unfrozen.");
card.setStatus(DebitCard.STATUS_ACTIVE);
card.setStatusChangedDate(new Date());
cardRepository.save(card);
auditService.record(AuditService.CARD_CONTROL, card.getMaskedNumber(), "Card unfrozen");
return card;
}
/** Updates the four usage controls and returns a human readable list of changes (empty if none). */
public String updateControls(Users user, Long cardId, boolean online, boolean international, boolean atm, boolean contactless) {
DebitCard card = requireLive(user, cardId);
List changes = new ArrayList<>();
if (card.isOnlinePurchases() != online) changes.add("online purchases " + onOff(online));
if (card.isInternationalUse() != international) changes.add("international use " + onOff(international));
if (card.isAtmWithdrawals() != atm) changes.add("ATM withdrawals " + onOff(atm));
if (card.isContactless() != contactless) changes.add("contactless " + onOff(contactless));
card.setOnlinePurchases(online);
card.setInternationalUse(international);
card.setAtmWithdrawals(atm);
card.setContactless(contactless);
cardRepository.save(card);
String details = String.join(", ", changes);
if (!changes.isEmpty()) auditService.record(AuditService.CARD_CONTROL, card.getMaskedNumber(), "Controls: " + details);
return details;
}
public String updateLimits(Users user, Long cardId, String spendLimitText, String atmLimitText) {
DebitCard card = requireLive(user, cardId);
BigDecimal spend = parseLimit(spendLimitText, MAX_SPEND_LIMIT, "Daily spend limit");
BigDecimal atm = parseLimit(atmLimitText, MAX_ATM_LIMIT, "Daily ATM limit");
List changes = new ArrayList<>();
if (card.getDailySpendLimit() == null || card.getDailySpendLimit().compareTo(spend) != 0)
changes.add("daily spend limit " + money(card.getDailySpendLimit()) + " -> " + money(spend));
if (card.getDailyAtmLimit() == null || card.getDailyAtmLimit().compareTo(atm) != 0)
changes.add("daily ATM limit " + money(card.getDailyAtmLimit()) + " -> " + money(atm));
card.setDailySpendLimit(spend);
card.setDailyAtmLimit(atm);
cardRepository.save(card);
String details = String.join(", ", changes);
if (!changes.isEmpty()) auditService.record(AuditService.CARD_CONTROL, card.getMaskedNumber(), "Limits: " + details);
return details;
}
/** Marks the card as replaced (lost/stolen) and issues a new card number for the same account with the same settings. */
public DebitCard replace(Users user, Long cardId) {
DebitCard old = requireLive(user, cardId);
old.setStatus(DebitCard.STATUS_REPLACED);
old.setStatusChangedDate(new Date());
cardRepository.save(old);
DebitCard card = newCard(user, old.getAccountId(), old);
auditService.record(AuditService.CARD_CONTROL, old.getMaskedNumber(),
"Reported lost/stolen; replaced by card " + card.getMaskedNumber());
return card;
}
@Override
public void deleteUserData(Users user) {
cardRepository.deleteByUsername(user.getUsername());
// Execute the delete before account removal. This is important on PostgreSQL,
// where the debit-card foreign key is checked when the account delete runs.
cardRepository.flush();
}
/** Generates a Luhn-valid 16 digit demo Visa number (prefix 4). */
static String generateCardNumber() {
StringBuilder sb = new StringBuilder("4");
for (int i = 0; i < 14; i++) sb.append(RANDOM.nextInt(10));
sb.append(luhnCheckDigit(sb.toString()));
return sb.toString();
}
static int luhnCheckDigit(String partial) {
int sum = 0;
boolean dbl = true;
for (int i = partial.length() - 1; i >= 0; i--) {
int d = partial.charAt(i) - '0';
if (dbl) { d *= 2; if (d > 9) d -= 9; }
sum += d;
dbl = !dbl;
}
return (10 - (sum % 10)) % 10;
}
static boolean isLuhnValid(String number) {
return number != null && number.length() > 1
&& luhnCheckDigit(number.substring(0, number.length() - 1)) == number.charAt(number.length() - 1) - '0';
}
private DebitCard newCard(Users user, Long accountId, DebitCard copyFrom) {
String number = generateCardNumber();
if (copyFrom != null) {
while (number.endsWith(copyFrom.getLastFour())) number = generateCardNumber();
}
Calendar cal = Calendar.getInstance();
cal.add(Calendar.YEAR, 3);

DebitCard card = new DebitCard();
card.setUsername(user.getUsername());
card.setAccountId(accountId);
card.setLastFour(number.substring(number.length() - 4));
card.setNetwork(copyFrom == null ? "VISA" : copyFrom.getNetwork());
card.setExpiryMonth(cal.get(Calendar.MONTH) + 1);
card.setExpiryYear(cal.get(Calendar.YEAR));
card.setCardholderName(cardholderName(user));
card.setStatus(DebitCard.STATUS_ACTIVE);
card.setOnlinePurchases(copyFrom == null || copyFrom.isOnlinePurchases());
card.setInternationalUse(copyFrom != null && copyFrom.isInternationalUse());
card.setAtmWithdrawals(copyFrom == null || copyFrom.isAtmWithdrawals());
card.setContactless(copyFrom == null || copyFrom.isContactless());
card.setDailySpendLimit(copyFrom == null || copyFrom.getDailySpendLimit() == null
        ? DEFAULT_SPEND_LIMIT : copyFrom.getDailySpendLimit());
card.setDailyAtmLimit(copyFrom == null || copyFrom.getDailyAtmLimit() == null
        ? DEFAULT_ATM_LIMIT : copyFrom.getDailyAtmLimit());
Date now = new Date();
card.setCreatedDate(now);
card.setStatusChangedDate(now);

// Saving here (rather than waiting for the first controls/limits update) makes
// card details and their defaults visible immediately after account creation.
return cardRepository.save(card);
}
private DebitCard requireOwned(Users user, Long cardId) {
DebitCard card = getOwnedCard(user, cardId);
if (card == null) throw new IllegalArgumentException("Card not found.");
return card;
}
private DebitCard requireLive(Users user, Long cardId) {
DebitCard card = requireOwned(user, cardId);
if (!card.isLive()) throw new IllegalStateException("This card has been replaced and can no longer be changed.");
return card;
}
private static BigDecimal parseLimit(String text, BigDecimal max, String label) {
BigDecimal value;
try {
value = new BigDecimal(text == null ? "" : text.trim().replace(",", ""));
} catch (NumberFormatException e) {
throw new IllegalArgumentException(label + " must be a number.");
}
if (value.signum() < 0 || value.compareTo(max) > 0)
throw new IllegalArgumentException(label + " must be between $0 and $" + String.format("%,d", max.intValue()) + ".");
if (value.stripTrailingZeros().scale() > 2)
throw new IllegalArgumentException(label + " can have at most 2 decimal places.");
return value.setScale(2);
}
private static String cardholderName(Users user) {
UserProfile p = user.getUserProfile();
if (p == null) return user.getUsername().toUpperCase();
String name = ((p.getFirstName() == null ? "" : p.getFirstName()) + " " + (p.getLastName() == null ? "" : p.getLastName())).trim();
return name.isEmpty() ? user.getUsername().toUpperCase() : name.toUpperCase();
}
private static String onOff(boolean b) { return b ? "on" : "off"; }
private static String money(BigDecimal v) { return v == null ? "none" : "$" + v.setScale(2).toPlainString(); }
private static String lastFour(Long accountNumber) {
String s = String.valueOf(accountNumber);
return s.length() <= 4 ? s : s.substring(s.length() - 4);
}
}