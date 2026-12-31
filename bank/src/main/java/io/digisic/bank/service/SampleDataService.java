package io.digisic.bank.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Calendar;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.github.javafaker.Faker;

import io.digisic.bank.model.Account;
import io.digisic.bank.model.AccountTransaction;
import io.digisic.bank.model.BillPayment;
import io.digisic.bank.model.Budget;
import io.digisic.bank.model.Payee;
import io.digisic.bank.model.SavingsGoal;
import io.digisic.bank.model.ScheduledPayment;
import io.digisic.bank.model.TransactionDispute;
import io.digisic.bank.model.UserProfile;
import io.digisic.bank.model.enums.NotificationType;
import io.digisic.bank.model.security.Role;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.util.Constants;
import io.digisic.bank.model.OwnershipType;
import io.digisic.bank.repository.*;

@Service
@Transactional
public class SampleDataService {

    @Autowired
    private AccountService accountService;

    @Autowired
    @Lazy
    private UserService userService;

    private static final Faker faker = new Faker(new Locale("en-US"));
    private static final Logger LOG = LoggerFactory.getLogger(SampleDataService.class);

    /* ==========================================================
     * Constants
     * ========================================================== */
    public static final String SMPL_MALE_EMAIL = "jsmith@demo.io";
    public static final String SMPL_FEMALE_EMAIL = "nsmith@demo.io";
    public static final String SMPL_COMMON_PASSWORD = "Demo123!";
    public static final String SMPL_MALE_FIRST_NAME = "Josh";
    public static final String SMPL_FEMALE_FIRST_NAME = "Nicole";
    public static final String SMPL_COMMON_LAST_NAME = "Smith";

    public static final String SMPL_JOINT_CHECKING = "Joint Checking";
    public static final String SMPL_JOINT_SAVINGS = "Joint Savings";
    public static final String SMPL_INDIVIDUAL_CHECKING = "Individual Checking";
    public static final String SMPL_EVERYDAY_CHECKING = "Everyday Checking";
    public static final String SMPL_INDIVIDUAL_SAVINGS = "Individual Savings";

    private static final String street = faker.address().streetAddress();
    private static final String city = faker.address().city();
    private static final String zip = faker.address().zipCode().split("-")[0];
    private static final String state = faker.address().stateAbbr();
    private static final String homePhone = faker.numerify("###-###-####");

    /* ==========================================================
     * Entry point
     * ========================================================== */
    public void loadSampleData() {

        if (userService.checkEmailAdressExists(SMPL_MALE_EMAIL) ||
            userService.checkEmailAdressExists(SMPL_FEMALE_EMAIL)) {
            return;
        }

        seedSampleData(createSampleMaleUser(), createSampleFemaleUser());
    }

    /*
     * Brings the two sample users up to the full demo data set. Every step checks what already
     * exists, so this is safe to run on each startup and on databases seeded by older versions.
     */
    public void seedSampleData(Users owner, Users coowner) {
        for (Users user : new Users[] { owner, coowner }) {
            if (accountService.getAllAccountsUser(user).isEmpty()) {
                createIndividualSavings(user);
                createIndividualChecking(user);
                LOG.info("** Created individual accounts for {}", user.getUsername());
            }
        }

        if (!hasJointAccounts(owner, coowner)) {
            createJointSavings(owner, coowner);
            createJointChecking(owner, coowner);
            LOG.info("** Created joint accounts for {} and {}", owner.getUsername(), coowner.getUsername());
        }

        for (Users user : new Users[] { owner, coowner }) {
            if (ensureTwoCheckingAccounts(user)) {
                LOG.info("** Added second checking account for {}", user.getUsername());
            }
            if (createSampleSavingsGoals(user)) {
                LOG.info("** Created sample savings goals for {}", user.getUsername());
            }
            if (createSampleBudgets(user)) {
                LOG.info("** Created sample budgets, spending and recurring charges for {}", user.getUsername());
            }
            if (createSampleBillPay(user)) {
                LOG.info("** Created sample payees and scheduled payments for {}", user.getUsername());
            }
        }

        if (createSampleDispute(owner)) {
            LOG.info("** Created sample transaction dispute for {}", owner.getUsername());
        }

        for (Users user : new Users[] { owner, coowner }) {
            if (createSampleNotifications(user)) {
                LOG.info("** Created sample notifications for {}", user.getUsername());
            }
        }
    }

    private boolean hasJointAccounts(Users owner, Users coowner) {
        return accountService.getAllAccountsUser(owner).stream()
                .anyMatch(a -> a.getCoowner() != null
                        && (coowner.getId().equals(a.getCoowner().getId()) || coowner.getId().equals(a.getOwner().getId())));
    }

    /*
     * "Create Data" (avatar menu): two new individual accounts as before, plus the full demo data set
     * for the signed-in user. For the two sample users the shared joint accounts are recreated if
     * missing; any other user gets a second checking account instead. Every step skips data the
     * user already has.
     */
    public void createDemoData(Users user) {
        createIndividualSavings(user);
        createIndividualChecking(user);

        Users partner = samplePartner(user);
        if (partner != null) {
            boolean userIsOwner = SMPL_MALE_EMAIL.equalsIgnoreCase(user.getUsername());
            Users owner = userIsOwner ? user : partner;
            Users coowner = userIsOwner ? partner : user;
            if (!hasJointAccounts(owner, coowner)) {
                createJointSavings(owner, coowner);
                createJointChecking(owner, coowner);
            }
        }

        ensureTwoCheckingAccounts(user);
        createSampleSavingsGoals(user);
        createSampleBudgets(user);
        createSampleBillPay(user);
        createSampleDispute(user);
        createSampleNotifications(user);
    }

    /* The other sample user when the given user is jsmith or nsmith, otherwise null. */
    private Users samplePartner(Users user) {
        String other = SMPL_MALE_EMAIL.equalsIgnoreCase(user.getUsername()) ? SMPL_FEMALE_EMAIL
                : SMPL_FEMALE_EMAIL.equalsIgnoreCase(user.getUsername()) ? SMPL_MALE_EMAIL : null;
        return other == null || !userService.checkEmailAdressExists(other) ? null : userService.findByUsername(other);
    }

    /* ==========================================================
     * Users
     * ========================================================== */
    public Users createSampleMaleUser() {
        return createUser(
                SMPL_MALE_EMAIL,
                SMPL_MALE_FIRST_NAME,
                "Mr.",
                "M"
        );
    }

    public Users createSampleFemaleUser() {
        return createUser(
                SMPL_FEMALE_EMAIL,
                SMPL_FEMALE_FIRST_NAME,
                "Mrs.",
                "F"
        );
    }

    private Users createUser(String email, String firstName, String title, String gender) {

        Users user = new Users(email, SMPL_COMMON_PASSWORD);
        UserProfile profile = new UserProfile();

        String ssn = faker.numerify("###-##-####");
        while (userService.checkSsnExists(ssn)) {
            ssn = faker.numerify("###-##-####");
        }

        profile.setEmailAddress(email);
        profile.setFirstName(firstName);
        profile.setLastName(SMPL_COMMON_LAST_NAME);
        profile.setTitle(title);
        profile.setGender(gender);
        profile.setDob(faker.date().birthday());
        profile.setSsn(ssn);
        profile.setAddress(street);
        profile.setCountry("US");
        profile.setLocality(city);
        profile.setPostalCode(zip);
        profile.setRegion(state);
        profile.setHomePhone(homePhone);
        profile.setMobilePhone(faker.numerify("###-###-####"));
        profile.setWorkPhone(faker.numerify("###-###-####"));

        user.setUserProfile(profile);

        userService.createUser(user, Role.ROLE_USER);
        userService.addRole(user, Role.ROLE_API);

        return user;
    }

    /* ==========================================================
     * Accounts
     * ========================================================== */
    public void createJointSavings(Users owner, Users coowner) {
        Account account = createBaseAccount(
                SMPL_JOINT_SAVINGS,
                owner,
                coowner,
                Constants.ACCT_SAV_STD_CODE,
                accountService.getOwnershipTypeJoint(),
                faker.random().nextInt(675, 2390),
                -2
        );

        addSavingsTransactions(account, 2);
    }

    public void createJointChecking(Users owner, Users coowner) {
        Account account = createBaseAccount(
                SMPL_JOINT_CHECKING,
                owner,
                coowner,
                Constants.ACCT_CHK_STD_CODE,
                accountService.getOwnershipTypeJoint(),
                faker.random().nextInt(2300, 2800),
                -2
        );

        addCheckingTransactions(account, owner);
    }

    public void createIndividualChecking(Users user) {
        createIndividualChecking(user, SMPL_INDIVIDUAL_CHECKING);
    }

    public void createIndividualChecking(Users user, String name) {
        Account account = createBaseAccount(
                name,
                user,
                null,
                Constants.ACCT_CHK_STD_CODE,
                accountService.getOwnershipTypeIndividual(),
                faker.random().nextInt(2300, 2800),
                -2
        );

        addCheckingTransactions(account, user);
    }

    public void createIndividualSavings(Users user) {
        Account account = createBaseAccount(
                SMPL_INDIVIDUAL_SAVINGS,
                user,
                null,
                Constants.ACCT_SAV_MMA_CODE,
                accountService.getOwnershipTypeIndividual(),
                faker.random().nextInt(800, 1900),
                -6
        );

        addSavingsTransactions(account, 6);
    }

    /* ==========================================================
     * Helpers
     * ========================================================== */
@Autowired
private AccountRepository accountRepository;

    private Account createBaseAccount(
            String name,
            Users owner,
            Users coowner,
            String acctCode,
            OwnershipType ownershipType,
            int openingBalance,
            int monthsBack) {

        GregorianCalendar cal = new GregorianCalendar();
        cal.add(Calendar.MONTH, monthsBack);

        Account account = new Account();
        account.setName(name);
        account.setOwner(owner);
        account.setCoowner(coowner);
        account.setDateOpened(cal.getTime());
        account.setOpeningBalance(BigDecimal.valueOf(openingBalance));
        account.setAccountType(accountService.getAccoutTypeByCode(acctCode));
        account.setOwnershipType(ownershipType);
        
        accountService.createNewAccount(account);
        return account;
    }

    private void addSavingsTransactions(Account account, int months) {
        GregorianCalendar cal = new GregorianCalendar();
        cal.add(Calendar.MONTH, -months);

        for (int i = 0; i < months; i++) {
            cal.add(Calendar.MONTH, 1);
            addInterestTransaction(account, new AccountTransaction(), cal);
        }
    }

    private void addCheckingTransactions(Account account, Users user) {
        List<Account> savings = accountService.getSavingsAccounts(user);
        GregorianCalendar cal = new GregorianCalendar();

        AccountTransaction txn = new AccountTransaction();
        txn.setTransactionDate(cal.getTime());
        txn.setDescription("Direct Deposit");
        txn.setAmount(BigDecimal.valueOf(2000));
        txn.setTransactionCategory(
                accountService.getTransactionCategoryByCode(Constants.ACCT_TRAN_CAT_INC_CODE));
        txn.setTransactionType(
                accountService.getTransactionTypeByCode(Constants.ACCT_TRAN_TYPE_DIRECT_DEP_CODE));

        accountService.creditTransaction(account, txn);

        if (!savings.isEmpty()) {
            AccountTransaction transfer = new AccountTransaction();
            transfer.setTransactionDate(new Date());
            transfer.setAmount(BigDecimal.valueOf(500));
            accountService.transfer(account, savings.get(0), transfer);
        }
    }

    private GregorianCalendar addDays(GregorianCalendar cal, int days) {
        GregorianCalendar copy = (GregorianCalendar) cal.clone();
        copy.add(Calendar.DAY_OF_MONTH, days);
        return copy;
    }

    /* ==========================================================
     * Savings goals, budgets and spending
     * ========================================================== */
    @Autowired
    private SavingsGoalRepository savingsGoalRepository;

    @Autowired
    private BudgetRepository budgetRepository;

    /* Gives the user a second (individual) checking account if they have fewer than two. */
    public boolean ensureTwoCheckingAccounts(Users user) {
        if (accountService.getCheckingAccounts(user).size() >= 2) {
            return false;
        }
        createIndividualChecking(user, SMPL_EVERYDAY_CHECKING);
        return true;
    }

    /* Two example goals linked to the user's savings accounts; skipped if the user already has goals. */
    public boolean createSampleSavingsGoals(Users user) {
        if (!savingsGoalRepository.findByUsernameOrderByCreatedDateAsc(user.getUsername()).isEmpty()) {
            return false;
        }
        List<Account> savings = accountService.getSavingsAccounts(user);
        if (savings.isEmpty()) {
            return false;
        }
        Account vacationAccount = savings.stream()
                .filter(a -> a.getCoowner() != null).findFirst().orElse(savings.get(0));
        Account emergencyAccount = savings.stream()
                .filter(a -> a.getCoowner() == null).findFirst().orElse(savings.get(0));

        saveGoal(user, "Summer Vacation", "plane", "3000.00", "450.00",
                LocalDate.now().plusMonths(8), vacationAccount);
        saveGoal(user, "Emergency Fund", "shield", "5000.00", "600.00",
                LocalDate.now().plusMonths(18), emergencyAccount);
        return true;
    }

    /* Four monthly budgets plus spending to track against; skipped if the user already has budgets. */
    public boolean createSampleBudgets(Users user) {
        if (!budgetRepository.findByUsername(user.getUsername()).isEmpty()) {
            return false;
        }
        String username = user.getUsername();
        budgetRepository.save(new Budget(username, Constants.ACCT_TRAN_CAT_FDD_CODE, new BigDecimal("600.00")));
        budgetRepository.save(new Budget(username, Constants.ACCT_TRAN_CAT_SHP_CODE, new BigDecimal("300.00")));
        budgetRepository.save(new Budget(username, Constants.ACCT_TRAN_CAT_AUT_CODE, new BigDecimal("250.00")));
        budgetRepository.save(new Budget(username, Constants.ACCT_TRAN_CAT_ENT_CODE, new BigDecimal("150.00")));

        // Use an individually owned account so joint-account spending is never counted twice.
        Account checking = individualChecking(user);
        if (checking != null) {
            addRecurringHistory(checking);
            addSampleSpending(checking);
            rebuildRunningBalances(checking);
        }
        return true;
    }

    /*
     * Subscription charges over previous months so Recurring Charges has something to find:
     * Netflix (its current-month charge is in addSampleSpending), Spotify, Planet Fitness,
     * Hulu with a price increase, and a Peloton subscription that stopped months ago.
     */
    public void addRecurringHistory(Account account) {
        backdateOpening(account, 8);
        for (int monthsAgo = 7; monthsAgo >= 5; monthsAgo--) {
            addPurchaseOn(account, monthDay(monthsAgo, 8), "Peloton App Membership", Constants.ACCT_TRAN_CAT_HLT_CODE, "12.99");
        }
        for (int monthsAgo = 4; monthsAgo >= 0; monthsAgo--) {
            addPurchaseOn(account, monthDay(monthsAgo, 5), "Planet Fitness", Constants.ACCT_TRAN_CAT_HLT_CODE, "24.99");
        }
        String[] hulu = { "14.99", "14.99", "17.99" };
        for (int monthsAgo = 3; monthsAgo >= 1; monthsAgo--) {
            addPurchaseOn(account, monthDay(monthsAgo, 4), "Netflix", Constants.ACCT_TRAN_CAT_ENT_CODE, "15.49");
            addPurchaseOn(account, monthDay(monthsAgo, 12), "Spotify Premium", Constants.ACCT_TRAN_CAT_ENT_CODE, "10.99");
            addPurchaseOn(account, monthDay(monthsAgo, 20), "Hulu", Constants.ACCT_TRAN_CAT_ENT_CODE, hulu[3 - monthsAgo]);
        }
    }

    /* Day of month N months ago; for the current month it is capped at today so nothing is future-dated. */
    private static LocalDate monthDay(int monthsAgo, int dayOfMonth) {
        LocalDate today = LocalDate.now();
        LocalDate month = today.minusMonths(monthsAgo);
        int day = Math.min(dayOfMonth, month.lengthOfMonth());
        return monthsAgo == 0 ? month.withDayOfMonth(Math.min(day, today.getDayOfMonth())) : month.withDayOfMonth(day);
    }

    private void backdateOpening(Account account, int monthsBack) {
        Account fresh = accountService.getAccountById(account.getId());
        Date opened = Date.from(LocalDate.now().minusMonths(monthsBack).withDayOfMonth(1)
                .atStartOfDay(ZoneId.systemDefault()).toInstant());
        if (fresh != null && (fresh.getDateOpened() == null || fresh.getDateOpened().after(opened))) {
            fresh.setDateOpened(opened);
            accountRepository.save(fresh);
            // The opening deposit is the account's first transaction; keep it on the opening date.
            accountTransactionRepository.findAllByAccount(fresh).stream()
                    .min(Comparator.comparing(AccountTransaction::getTransactionNumber))
                    .ifPresent(first -> {
                        first.setTransactionDate(opened);
                        accountTransactionRepository.save(first);
                    });
        }
    }

    /*
     * Sample history is inserted out of date order (backdated charges after today's deposits), so
     * recompute each running balance in date order. The final balance is unchanged.
     */
    private void rebuildRunningBalances(Account account) {
        List<AccountTransaction> txs = new ArrayList<>(accountTransactionRepository.findAllByAccount(account));
        txs.sort(Comparator.comparing(AccountTransaction::getTransactionDate)
                .thenComparing(AccountTransaction::getTransactionNumber));
        BigDecimal running = BigDecimal.ZERO;
        for (AccountTransaction t : txs) {
            running = running.add(t.getAmount());
            t.setRunningBalance(running);
        }
        accountTransactionRepository.saveAll(txs);
    }

    private Account individualChecking(Users user) {
        return accountService.getCheckingAccounts(user).stream()
                .filter(a -> a.getCoowner() == null)
                .findFirst().orElse(null);
    }

    /* ==========================================================
     * Bill pay and disputes
     * ========================================================== */
    @Autowired
    private PayeeRepository payeeRepository;

    @Autowired
    private ScheduledPaymentRepository scheduledPaymentRepository;

    @Autowired
    private BillPaymentRepository billPaymentRepository;

    @Autowired
    private TransactionDisputeRepository disputeRepository;

    @Autowired
    private AccountTransactionRepository accountTransactionRepository;

    /*
     * Three payees, three months of electricity payments (which also show up as a recurring
     * charge) and upcoming scheduled payments; skipped if the user already has payees.
     */
    public boolean createSampleBillPay(Users user) {
        if (!payeeRepository.findByUsernameOrderByNameAsc(user.getUsername()).isEmpty()) {
            return false;
        }
        Account checking = individualChecking(user);
        if (checking == null) {
            return false;
        }
        Payee electric = savePayee(user, "City Power & Electric", "88231457");
        Payee internet = savePayee(user, "Xfinity Internet", "8155-2210-0044");
        Payee insurance = savePayee(user, "State Farm Insurance", "SF-4410-2291");

        String[] electricBills = { "118.20", "131.75", "124.50" };
        for (int monthsAgo = 3; monthsAgo >= 1; monthsAgo--) {
            LocalDate date = monthDay(monthsAgo, 15);
            BigDecimal amount = new BigDecimal(electricBills[3 - monthsAgo]);
            AccountTransaction txn = addPurchaseOn(checking, date,
                    "Bill Pay - " + electric.getName() + " " + electric.getMaskedReference(),
                    Constants.ACCT_TRAN_CAT_BIL_CODE, amount.toPlainString(), Constants.ACCT_TRAN_TYPE_PAYMENT_CODE);

            BillPayment paid = new BillPayment();
            paid.setUsername(user.getUsername());
            paid.setPayeeName(electric.getName());
            paid.setFromAccountId(checking.getId());
            paid.setAmount(amount);
            paid.setPaymentDate(Date.from(date.atTime(6, 0).atZone(ZoneId.systemDefault()).toInstant()));
            paid.setStatus(BillPayment.Status.PAID);
            paid.setMessage("Paid from " + checking.getName());
            paid.setTransactionNumber(txn.getTransactionNumber());
            billPaymentRepository.save(paid);
        }

        rebuildRunningBalances(checking);

        LocalDate today = LocalDate.now();
        saveSchedule(user, electric, checking, "124.50", ScheduledPayment.Frequency.MONTHLY, nextDayOfMonth(today, 15), 3, null);
        saveSchedule(user, internet, checking, "79.99", ScheduledPayment.Frequency.MONTHLY, nextDayOfMonth(today, 22), 0, null);
        saveSchedule(user, insurance, checking, "310.00", ScheduledPayment.Frequency.ONCE, today.plusDays(10), 0, "Semi-annual auto premium");

        // Examples that show every recurrence type, and one that fails when the scheduler runs it.
        Payee gym = savePayee(user, "FitLife Gym", "FL-20931");
        Payee car = savePayee(user, "Northway Auto Finance", "NAF-7712-04");
        Payee school = savePayee(user, "Westbrook University", "WU-55-10394");
        saveSchedule(user, gym, checking, "12.99", ScheduledPayment.Frequency.WEEKLY, today.plusDays(3), 0, "Weekly class pass");
        saveSchedule(user, car, checking, "389.00", ScheduledPayment.Frequency.BIWEEKLY, today.plusDays(5), 0, "Car loan instalment");
        saveSchedule(user, school, checking, "18500.00", ScheduledPayment.Frequency.MONTHLY, today, 0, "Tuition instalment (fails: insufficient funds)");
        return true;
    }

    /* One open dispute on the user's Amazon.com purchase; skipped if the user has any disputes. */
    public boolean createSampleDispute(Users user) {
        if (!disputeRepository.findByUsernameOrderByCreatedDateDesc(user.getUsername()).isEmpty()) {
            return false;
        }
        Account checking = individualChecking(user);
        AccountTransaction listed = checking == null || checking.getAccountTransactionList() == null ? null
                : checking.getAccountTransactionList().stream()
                        .filter(t -> "Amazon.com".equals(t.getDescription()) && t.getAmount().signum() < 0)
                        .findFirst().orElse(null);
        // Re-read by number: the listed instance may be the pre-cascade copy without an id.
        AccountTransaction purchase = listed == null ? null
                : accountTransactionRepository.findByTransactionNumber(listed.getTransactionNumber());
        if (purchase == null) {
            return false;
        }
        TransactionDispute d = new TransactionDispute();
        d.setUsername(user.getUsername());
        d.setAccountId(checking.getId());
        d.setAccountName(checking.getName());
        d.setTransactionId(purchase.getId());
        d.setTransactionNumber(purchase.getTransactionNumber());
        d.setTransactionDate(purchase.getTransactionDate());
        d.setTransactionDescription(purchase.getDescription());
        d.setCategoryCode(purchase.getTransactionCategory() == null ? null : purchase.getTransactionCategory().getCode());
        d.setAmount(purchase.getAmount().abs());
        d.setReason(TransactionDispute.Reason.NOT_RECEIVED);
        d.setDetails("Order shows as delivered but the package never arrived.");
        d.setStatus(TransactionDispute.Status.SUBMITTED);
        d.setCreatedDate(new Date());
        disputeRepository.save(d);
        return true;
    }

    @Autowired
    private NotificationService notificationService;

    /*
     * A realistic notification history matching the sample data (bill payments, the Hulu price
     * rise, the Shopping budget overrun, the Amazon dispute). Skipped if the user has any notifications.
     */
    public boolean createSampleNotifications(Users user) {
        if (notificationService.hasAny(user)) {
            return false;
        }
        Account checking = individualChecking(user);
        String from = checking == null ? "checking" : checking.getName();
        LocalDate today = LocalDate.now();

        notificationService.notify(user, NotificationType.NEW_ACCOUNT,
                "Welcome to Digital Bank! Your checking and savings accounts are ready to use.", "/home",
                at(today.minusMonths(3).withDayOfMonth(1), 9), true);
        notificationService.notify(user, NotificationType.BILL_PAY,
                "Bill Pay: $124.50 paid to City Power & Electric from " + from, "/billpay",
                at(monthDay(1, 15), 6), true);
        notificationService.notify(user, NotificationType.ALERT,
                "Hulu raised its price from $14.99 to $17.99 a month. Review your subscriptions.", "/recurring",
                at(monthDay(1, 20), 13), false);
        if (!disputeRepository.findByUsernameOrderByCreatedDateDesc(user.getUsername()).isEmpty()) {
            notificationService.notify(user, NotificationType.DISPUTE,
                    "We received your dispute of $189.99 at Amazon.com and will review it shortly.", "/disputes",
                    hoursAgo(5), false);
        }
        notificationService.notify(user, NotificationType.WARNING,
                "You've gone over your $300.00 Shopping budget this month.", "/budgets",
                hoursAgo(3), false);
        notificationService.notify(user, NotificationType.BILL_PAY,
                "Upcoming: $310.00 to State Farm Insurance is scheduled for "
                        + today.plusDays(10).format(java.time.format.DateTimeFormatter.ofPattern("MMM d", Locale.US)) + ".",
                "/billpay", hoursAgo(1), false);
        return true;
    }

    private static Date at(LocalDate day, int hour) {
        return Date.from(day.atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant());
    }

    /*
     * Noon on the given day, except for today: 30 minutes ago (but not before midnight), so sample
     * purchases are never in the future and anything the user does next is listed above them.
     */
    private static Date sampleTime(LocalDate day) {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        java.time.LocalDateTime t = day.atTime(12, 0);
        if (t.isAfter(now)) {
            java.time.LocalDateTime earlier = now.minusMinutes(30);
            t = earlier.toLocalDate().isBefore(day) ? day.atStartOfDay() : earlier;
        }
        return Date.from(t.atZone(ZoneId.systemDefault()).toInstant());
    }

    private static Date hoursAgo(int hours) {
        return Date.from(java.time.Instant.now().minus(java.time.Duration.ofHours(hours)));
    }

    private Payee savePayee(Users user, String name, String reference) {
        Payee p = new Payee();
        p.setUsername(user.getUsername());
        p.setName(name);
        p.setAccountReference(reference);
        p.setCategoryCode(Constants.ACCT_TRAN_CAT_BIL_CODE);
        p.setCreatedDate(new Date());
        return payeeRepository.save(p);
    }

    private void saveSchedule(Users user, Payee payee, Account from, String amount, ScheduledPayment.Frequency frequency,
                              LocalDate next, int paymentsMade, String memo) {
        ScheduledPayment s = new ScheduledPayment();
        s.setUsername(user.getUsername());
        s.setPayeeId(payee.getId());
        s.setFromAccountId(from.getId());
        s.setAmount(new BigDecimal(amount));
        s.setFrequency(frequency);
        s.setAnchorDay(next.getDayOfMonth());
        s.setNextPaymentDate(next);
        s.setPaymentsMade(paymentsMade);
        s.setMemo(memo);
        s.setStatus(ScheduledPayment.Status.ACTIVE);
        s.setCreatedDate(new Date());
        if (paymentsMade > 0) {
            s.setLastPaymentDate(monthDay(1, next.getDayOfMonth()));
            s.setLastResult("Paid $" + amount + " on " + s.getLastPaymentDate());
        }
        scheduledPaymentRepository.save(s);
    }

    /* The next date strictly after today that falls on the given day of the month. */
    private static LocalDate nextDayOfMonth(LocalDate today, int day) {
        LocalDate candidate = today.withDayOfMonth(Math.min(day, today.lengthOfMonth()));
        if (!candidate.isAfter(today)) {
            LocalDate next = today.plusMonths(1);
            candidate = next.withDayOfMonth(Math.min(day, next.lengthOfMonth()));
        }
        return candidate;
    }

    /*
     * Current-month purchases on the account so the sample budgets show progress:
     * Food & Dining ~72% (on track), Shopping over limit, Auto ~84% (warning), Entertainment ~31%.
     */
    public void addSampleSpending(Account account) {
        addPurchase(account, 1, "Whole Foods Market", Constants.ACCT_TRAN_CAT_FDD_CODE, "142.37");
        addPurchase(account, 2, "Shell Gas Station", Constants.ACCT_TRAN_CAT_AUT_CODE, "58.20");
        addPurchase(account, 3, "Amazon.com", Constants.ACCT_TRAN_CAT_SHP_CODE, "189.99");
        addPurchase(account, 4, "Netflix", Constants.ACCT_TRAN_CAT_ENT_CODE, "15.49");
        addPurchase(account, 5, "Olive Garden", Constants.ACCT_TRAN_CAT_FDD_CODE, "68.45");
        addPurchase(account, 6, "Jiffy Lube Oil Change", Constants.ACCT_TRAN_CAT_AUT_CODE, "89.99");
        addPurchase(account, 7, "Target", Constants.ACCT_TRAN_CAT_SHP_CODE, "151.26");
        addPurchase(account, 8, "Trader Joe's", Constants.ACCT_TRAN_CAT_FDD_CODE, "118.62");
        addPurchase(account, 9, "AMC Theatres", Constants.ACCT_TRAN_CAT_ENT_CODE, "31.00");
        addPurchase(account, 10, "Chevron", Constants.ACCT_TRAN_CAT_AUT_CODE, "61.75");
        addPurchase(account, 11, "Starbucks", Constants.ACCT_TRAN_CAT_FDD_CODE, "104.80");
    }

    private void addPurchase(Account account, int dayOfMonth, String description, String categoryCode, String amount) {
        addPurchaseOn(account, monthDay(0, dayOfMonth), description, categoryCode, amount);
    }

    private AccountTransaction addPurchaseOn(Account account, LocalDate date, String description, String categoryCode, String amount) {
        return addPurchaseOn(account, date, description, categoryCode, amount, Constants.ACCT_TRAN_TYPE_POS_CODE);
    }

    private AccountTransaction addPurchaseOn(Account account, LocalDate date, String description, String categoryCode,
                                             String amount, String typeCode) {
        AccountTransaction txn = new AccountTransaction();
        txn.setTransactionDate(sampleTime(date));
        txn.setDescription(description);
        txn.setAmount(new BigDecimal(amount));
        txn.setTransactionCategory(accountService.getTransactionCategoryByCode(categoryCode));
        txn.setTransactionType(accountService.getTransactionTypeByCode(typeCode));
        accountService.debitTransaction(account, txn);
        return txn;
    }

    private void saveGoal(Users user, String name, String icon, String target, String saved,
                          LocalDate targetDate, Account savingsAccount) {
        // Never claim more saved toward a goal than the linked account holds.
        BigDecimal savedAmount = new BigDecimal(saved).min(savingsAccount.getCurrentBalance().max(BigDecimal.ZERO))
                .setScale(2, RoundingMode.HALF_UP);

        SavingsGoal goal = new SavingsGoal();
        goal.setUsername(user.getUsername());
        goal.setName(name);
        goal.setIcon(icon);
        goal.setTargetAmount(new BigDecimal(target));
        goal.setTargetDate(targetDate);
        goal.setAccountId(savingsAccount.getId());
        goal.setSavedAmount(savedAmount);
        goal.setCreatedDate(new Date());
        goal.setStatus(SavingsGoal.Status.ACTIVE);
        savingsGoalRepository.save(goal);
    }

    private void addInterestTransaction(
            Account account,
            AccountTransaction transaction,
            GregorianCalendar cal) {

        transaction = new AccountTransaction();
        transaction.setTransactionDate(cal.getTime());
        transaction.setDescription("Monthly Interest");
        transaction.setAmount(BigDecimal.valueOf(faker.random().nextDouble() + 5));
        transaction.setTransactionCategory(
                accountService.getTransactionCategoryByCode(Constants.ACCT_TRAN_CAT_INC_CODE));
        transaction.setTransactionType(
                accountService.getTransactionTypeByCode(Constants.ACCT_TRAN_TYPE_INT_CODE));

        accountService.creditTransaction(account, transaction);
    }
}