package io.digisic.bank.controller.web;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.*;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import io.digisic.bank.feature.Feature;
import io.digisic.bank.feature.FeatureFlagService;
import io.digisic.bank.model.AccountTransaction;
import io.digisic.bank.model.AuditChannel;
import io.digisic.bank.model.AuditEvent;
import io.digisic.bank.model.TransactionType;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.AccountService;
import io.digisic.bank.service.AdminService;
import io.digisic.bank.service.AdminService.TransactionFilter;
import io.digisic.bank.service.AuditActivityService;
import io.digisic.bank.service.AuditService;
import io.digisic.bank.service.AuditService.AuditQuery;
import io.digisic.bank.service.CurrencyService;
import io.digisic.bank.service.UserService;

/*
 * Back-office screens. Access is restricted to ROLE_ADMIN by MultiHttpSecurityConfig.
 */
@Controller
@RequestMapping("/admin")
public class AdminController extends WebCommonController {

    private static final int PAGE_SIZE = 25;
    private static final List<String> AUDIT_ACTIONS = List.of(
            AuditService.LOGIN_SUCCESS, AuditService.LOGIN_FAILURE, AuditService.ADMIN_LOCK_USER,
            AuditService.ADMIN_UNLOCK_USER, AuditService.ADMIN_RESET_PASS, AuditService.ADMIN_ROLE_CHANGE,
            AuditService.ADMIN_FEATURE, AuditService.FEATURE_TOGGLE, AuditService.P2P_TRANSFER,
            AuditService.CARD_CONTROL, AuditService.LOAN_APPLICATION, AuditService.LOAN_PAYMENT,
            AuditService.SAVINGS_GOAL, AuditService.BUDGET, AuditService.BILL_PAY, AuditService.DISPUTE,
            AuditService.STATEMENT_EXPORT,
            AuditService.CURRENCY_PREFERENCE, AuditService.ADMIN_FX_RATE);

    @Autowired private AdminService adminService;
    @Autowired private UserService userService;
    @Autowired private AccountService accountService;
    @Autowired private AuditService auditService;
    @Autowired private AuditActivityService auditActivity;
    @Autowired private FeatureFlagService featureFlags;
    @Autowired private CurrencyService currencyService;

    // ------------------------------------------------------------ dashboard

    @GetMapping({"", "/"})
    public String dashboard(Principal principal, Model model) {
        setDisplayDefaults(principal, model);
        model.addAllAttributes(adminService.dashboard());
        return "admin/dashboard";
    }

    // ------------------------------------------------------------ sign-in methods report

    @GetMapping("/sign-in-methods")
    public String signInMethods(Principal principal, Model model, @RequestParam(defaultValue = "7") int days) {
        setDisplayDefaults(principal, model);
        int d = days == 1 || days == 30 || days == 90 ? days : 7;
        List<AuditService.MethodRow> rows = auditService.signInMethods(new Date(System.currentTimeMillis() - d * 86_400_000L));
        long success = rows.stream().mapToLong(AuditService.MethodRow::getSuccess).sum();
        long failed = rows.stream().mapToLong(AuditService.MethodRow::getFailed).sum();
        model.addAttribute("rows", rows);
        model.addAttribute("days", d);
        model.addAttribute("totalSuccess", success);
        model.addAttribute("totalFailed", failed);
        model.addAttribute("maxTotal", rows.stream().mapToLong(AuditService.MethodRow::getTotal).max().orElse(1));
        return "admin/sign-in-methods";
    }

    // ------------------------------------------------------------ customers

    @GetMapping("/customers")
    public String customers(Principal principal, Model model,
                            @RequestParam(required = false) String q,
                            @RequestParam(required = false) String status,
                            @RequestParam(defaultValue = "0") int page) {
        setDisplayDefaults(principal, model);
        List<Users> all = adminService.searchCustomers(q, status);
        int pages = Math.max(1, (all.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int current = Math.min(Math.max(page, 0), pages - 1);
        List<Users> slice = all.subList(current * PAGE_SIZE, Math.min(all.size(), (current + 1) * PAGE_SIZE));
        model.addAttribute("rows", adminService.customerRows(slice));
        model.addAttribute("total", all.size());
        model.addAttribute("page", current);
        model.addAttribute("pages", pages);
        model.addAttribute("q", q);
        model.addAttribute("status", status);
        return "admin/customers";
    }

    @GetMapping("/customers/{id}")
    public String customer(Principal principal, Model model, @PathVariable Long id) {
        setDisplayDefaults(principal, model);
        Users user = userService.findById(id);
        if (user == null) {
            model.addAttribute(MODEL_ATT_ERROR_MSG, "Customer not found.");
            return customers(principal, model, null, null, 0);
        }
        TransactionFilter f = new TransactionFilter();
        f.userId = user.getId();

        Map<String, Boolean> flags = new LinkedHashMap<>();
        for (Feature feature : Feature.values())
            flags.put(feature.getKey(), featureFlags.isEnabled(user.getUsername(), feature.getKey()));

        model.addAttribute("customer", user);
        model.addAttribute("customerStatus", AdminService.status(user));
        model.addAttribute("customerIsAdmin", adminService.isAdmin(user));
        model.addAttribute("isSelf", user.getUsername().equals(principal.getName()));
        model.addAttribute("maskedSsn", maskSsn(user.getUserProfile() == null ? null : user.getUserProfile().getSsn()));
        model.addAttribute("accounts", adminService.accountsOf(user));
        model.addAttribute("transactions", adminService.recentTransactions(f, 20));
        model.addAttribute("auditEvents", auditService.recentForUser(user.getUsername(), 15));
        model.addAttribute("features", Feature.values());
        model.addAttribute("flags", flags);
        return "admin/customer";
    }

    @PostMapping("/customers/{id}/{action:lock|unlock|enable|disable|reset-password|grant-admin|revoke-admin}")
    public String customerAction(Principal principal, @PathVariable Long id, @PathVariable String action,
                                 RedirectAttributes flash) {
        Users actor = userService.findByUsername(principal.getName());
        Users target = userService.findById(id);
        if (target == null) {
            flash.addFlashAttribute(MODEL_ATT_ERROR_MSG, "Customer not found.");
            return "redirect:/admin/customers";
        }
        try {
            String msg;
            switch (action) {
                case "lock":           adminService.setLocked(actor, target, true);  msg = "Account locked. The customer can no longer sign in."; break;
                case "unlock":         adminService.setLocked(actor, target, false); msg = "Account unlocked."; break;
                case "enable":         adminService.setEnabled(actor, target, true);  msg = "Account enabled."; break;
                case "disable":        adminService.setEnabled(actor, target, false); msg = "Account disabled."; break;
                case "grant-admin":    adminService.setAdminRole(actor, target, true);  msg = "Administrator role granted."; break;
                case "revoke-admin":   adminService.setAdminRole(actor, target, false); msg = "Administrator role revoked."; break;
                default:
                    flash.addFlashAttribute("tempPassword", adminService.resetPassword(target));
                    msg = "Password reset. Share the temporary password with the customer securely.";
            }
            flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, msg);
        } catch (IllegalStateException e) {
            flash.addFlashAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
        }
        return "redirect:/admin/customers/" + id;
    }

    // -------------------------------------------------------- feature flags

    @GetMapping("/features")
    public String features(Principal principal, Model model) {
        setDisplayDefaults(principal, model);
        List<Users> users = adminService.searchCustomers(null, null);
        Map<String, Set<String>> enabled = new LinkedHashMap<>();
        for (Feature f : Feature.values()) {
            Set<String> names = featureFlags.enabledUsernames(f.getKey());
            if (f.isDefaultEnabled()) {
                names = new HashSet<>();
                for (Users u : users) if (featureFlags.isEnabled(u.getUsername(), f.getKey())) names.add(u.getUsername());
            }
            enabled.put(f.getKey(), names);
        }
        model.addAttribute("features", Feature.values());
        model.addAttribute("users", users);
        model.addAttribute("enabled", enabled);
        return "admin/features";
    }

    @PostMapping("/features/{key}/all")
    public String featureForAll(@PathVariable String key, @RequestParam boolean enabled, RedirectAttributes flash) {
        Feature feature = feature(key);
        if (feature == null) {
            flash.addFlashAttribute(MODEL_ATT_ERROR_MSG, "Unknown feature.");
            return "redirect:/admin/features";
        }
        List<Users> users = adminService.searchCustomers(null, null);
        users.forEach(u -> featureFlags.setEnabled(u.getUsername(), key, enabled));
        auditService.record(AuditService.ADMIN_FEATURE, "all users", key + (enabled ? " enabled" : " disabled"));
        flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "'" + feature.getLabel() + "' " + (enabled ? "enabled" : "disabled")
                + " for " + users.size() + " users.");
        return "redirect:/admin/features";
    }

    @PostMapping("/features/{key}/user/{id}")
    public String featureForUser(@PathVariable String key, @PathVariable Long id, @RequestParam boolean enabled,
                                 @RequestParam(defaultValue = "features") String returnTo, RedirectAttributes flash) {
        Users target = userService.findById(id);
        Feature feature = feature(key);
        String back = "customer".equals(returnTo) ? "redirect:/admin/customers/" + id : "redirect:/admin/features";
        if (target == null || feature == null) {
            flash.addFlashAttribute(MODEL_ATT_ERROR_MSG, "Unknown customer or feature.");
            return back;
        }
        featureFlags.setEnabled(target.getUsername(), key, enabled);
        auditService.record(AuditService.ADMIN_FEATURE, target.getUsername(), key + (enabled ? " enabled" : " disabled"));
        flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "'" + feature.getLabel() + "' " + (enabled ? "enabled" : "disabled")
                + " for " + target.getUsername() + ".");
        return back;
    }

    // --------------------------------------------------------- transactions

    @GetMapping("/transactions")
    public String transactions(Principal principal, Model model,
                               @RequestParam(required = false) String q,
                               @RequestParam(required = false) String type,
                               @RequestParam(required = false) String min,
                               @RequestParam(required = false) String max,
                               @RequestParam(required = false) String from,
                               @RequestParam(required = false) String to,
                               @RequestParam(defaultValue = "false") boolean flagged,
                               @RequestParam(defaultValue = "0") int page) {
        setDisplayDefaults(principal, model);
        TransactionFilter f = new TransactionFilter();
        f.q = q;
        f.type = type;
        f.flagged = flagged;
        List<String> errors = new ArrayList<>();
        f.min = parseAmount(min, "Minimum amount", errors);
        f.max = parseAmount(max, "Maximum amount", errors);
        f.from = parseDate(from, "From date", errors);
        f.to = parseDate(to, "To date", errors);
        if (f.from != null && f.to != null && f.from.isAfter(f.to)) errors.add("From date must be on or before To date.");
        if (!errors.isEmpty()) {
            model.addAttribute(MODEL_ATT_ERROR_MSG, String.join(" ", errors));
            f = new TransactionFilter();
        }
        Page<AccountTransaction> result = adminService.searchTransactions(f, page, PAGE_SIZE);
        model.addAttribute("result", result);
        model.addAttribute("types", accountService.getTransactionType().stream()
                .sorted(Comparator.comparing(TransactionType::getName)).toList());
        model.addAttribute("largeThreshold", AdminService.LARGE_TRANSACTION);
        model.addAttribute("q", q);
        model.addAttribute("type", type);
        model.addAttribute("min", min);
        model.addAttribute("max", max);
        model.addAttribute("from", from);
        model.addAttribute("to", to);
        model.addAttribute("flagged", flagged);
        return "admin/transactions";
    }

    // -------------------------------------------------------- exchange rates

    @GetMapping("/currencies")
    public String currencies(Principal principal, Model model) {
        setDisplayDefaults(principal, model);
        model.addAttribute("rates", currencyService.rateTable());
        Map<String, CurrencyService.Ccy> ccyMap = new LinkedHashMap<>();
        for (CurrencyService.Ccy c : CurrencyService.Ccy.values()) ccyMap.put(c.name(), c);
        model.addAttribute("ccyMap", ccyMap);
        return "admin/currencies";
    }

    @PostMapping("/currencies/{code}")
    public String updateRate(Principal principal, @PathVariable String code, @RequestParam String rate,
                             RedirectAttributes flash) {
        try {
            BigDecimal value = new BigDecimal(rate.trim());
            currencyService.updateRate(code, value, principal.getName());
            auditService.record(AuditService.ADMIN_FX_RATE, code.toUpperCase(), "1 USD = " + value.toPlainString());
            flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Rate for " + code.toUpperCase() + " updated.");
        } catch (NumberFormatException e) {
            flash.addFlashAttribute(MODEL_ATT_ERROR_MSG, "Rate must be a number.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
        }
        return "redirect:/admin/currencies";
    }

    // ----------------------------------------------------------------- audit

    @GetMapping("/audit")
    public String audit(Principal principal, Model model,
                        @RequestParam(required = false) String actor,
                        @RequestParam(required = false) String action,
                        @RequestParam(required = false) String channel,
                        @RequestParam(required = false) String location,
                        @RequestParam(name = "exclude_action", required = false) String excludeAction,
                        @RequestParam(name = "exclude_channel", required = false) String excludeChannel,
                        @RequestParam(name = "exclude_location", required = false) String excludeLocation,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                        @RequestParam(name = "from_time", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime fromTime,
                        @RequestParam(name = "until_time", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime untilTime,
                        @RequestParam(defaultValue = "7") int days,
                        @RequestParam(defaultValue = "0") int page) {
        setDisplayDefaults(principal, model);
        ZoneId zone = ZoneId.systemDefault();
        Date since;
        Date until = null;
        if (fromTime != null) {
            since = Date.from(fromTime.atZone(zone).toInstant());
            if (untilTime != null && untilTime.isAfter(fromTime)) until = Date.from(untilTime.atZone(zone).toInstant());
        } else if (from != null) {
            since = Date.from(from.atStartOfDay(zone).toInstant());
            if (to != null && !to.isBefore(from)) until = Date.from(to.plusDays(1).atStartOfDay(zone).toInstant());
        } else {
            since = days > 0 ? new Date(System.currentTimeMillis() - days * 24L * 60 * 60 * 1000) : null;
        }
        List<String> actions = validActions(csv(action)), excludeActions = validActions(csv(excludeAction));
        List<String> channels = validChannels(csv(channel)), excludeChannels = validChannels(csv(excludeChannel));
        List<String> locations = csv(location), excludeLocations = csv(excludeLocation);
        Page<AuditEvent> result = auditService.search(new AuditQuery(actor, actions, channels, locations,
                excludeActions, excludeChannels, excludeLocations, since, until), Math.max(page, 0), 50);

        List<String> active = new ArrayList<>();
        if (actions.size() > 1) active.add("Events: " + String.join(", ", actions));
        if (channels.size() > 1) active.add("Channels: " + String.join(", ", channels));
        if (!locations.isEmpty()) active.add("Location: " + String.join(", ", locations));
        if (!excludeActions.isEmpty()) active.add("Excluding events: " + String.join(", ", excludeActions));
        if (!excludeChannels.isEmpty()) active.add("Excluding channels: " + String.join(", ", excludeChannels));
        if (!excludeLocations.isEmpty()) active.add("Excluding locations: " + String.join(", ", excludeLocations));
        if (fromTime != null) active.add("Time: " + fromTime.toString().replace('T', ' ')
                + (untilTime != null ? " to " + untilTime.toString().replace('T', ' ') : " onwards"));
        else if (from != null) active.add("Dates: " + from + (to != null ? " to " + to : " onwards"));

        model.addAttribute("result", result);
        model.addAttribute("actions", AUDIT_ACTIONS);
        model.addAttribute("actor", actor);
        model.addAttribute("action", join(actions));
        model.addAttribute("channel", join(channels));
        model.addAttribute("location", join(locations));
        model.addAttribute("excludeAction", join(excludeActions));
        model.addAttribute("excludeChannel", join(excludeChannels));
        model.addAttribute("excludeLocation", join(excludeLocations));
        model.addAttribute("fromTime", fromTime == null ? null : fromTime.toString());
        model.addAttribute("untilTime", fromTime == null || untilTime == null ? null : untilTime.toString());
        model.addAttribute("fromDate", fromTime != null || from == null ? null : from.toString());
        model.addAttribute("toDate", from == null || to == null ? null : to.toString());
        model.addAttribute("activeFilters", active);
        model.addAttribute("channels", AuditChannel.values());
        model.addAttribute("days", days);
        return "admin/audit";
    }

    // ------------------------------------------- dashboard charts (JSON)

    /** Audit events over time for the dashboard's Audit activity card. */
    @GetMapping("/audit-activity")
    @ResponseBody
    public AuditActivityService.Report auditActivity(
            @RequestParam(defaultValue = "7d") String range,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "event") String groupBy,
            @RequestParam(defaultValue = "channel") String filterField,
            @RequestParam(defaultValue = "exclude") String mode,
            @RequestParam(required = false) String values,
            @RequestParam(defaultValue = "false") boolean hourly,
            @RequestParam(defaultValue = "0") int fromHour,
            @RequestParam(defaultValue = "23") int toHour) {
        AuditActivityService.Dimension field = AuditActivityService.Dimension.of(filterField, AuditActivityService.Dimension.CHANNEL);
        List<String> selected = csv(values);
        if (field == AuditActivityService.Dimension.CHANNEL) selected = validChannels(selected);
        return auditActivity.report(AuditActivityService.Span.of(range), from, to,
                AuditActivityService.Dimension.of(groupBy, AuditActivityService.Dimension.EVENT), field,
                !"exclude".equalsIgnoreCase(mode), new LinkedHashSet<>(selected), LocalDate.now(),
                hourly, fromHour, toHour);
    }

    /** Credits and debits for the same date range, for the dashboard's transaction volume chart. */
    @GetMapping("/volume")
    @ResponseBody
    public Map<String, Object> volume(
            @RequestParam(defaultValue = "7d") String range,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "false") boolean hourly,
            @RequestParam(defaultValue = "0") int fromHour,
            @RequestParam(defaultValue = "23") int toHour) {
        return adminService.volume(auditActivity.window(AuditActivityService.Span.of(range), from, to, LocalDate.now(),
                hourly, fromHour, toHour));
    }

    /* Comma separated request value -> trimmed, non-empty, de-duplicated list (bounded). */
    private static List<String> csv(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        Set<String> out = new LinkedHashSet<>();
        for (String part : raw.split(",")) {
            String v = part.trim();
            if (!v.isEmpty() && v.length() <= 128) out.add(v);
            if (out.size() >= 20) break;
        }
        return new ArrayList<>(out);
    }

    private static List<String> validActions(List<String> in) {
        List<String> out = new ArrayList<>();
        for (String a : in) if (a.matches("[A-Za-z0-9_]{1,64}")) out.add(a.toUpperCase(Locale.ROOT));
        return out;
    }

    private static List<String> validChannels(List<String> in) {
        List<String> out = new ArrayList<>();
        for (String c : in) {
            String u = c.toUpperCase(Locale.ROOT);
            if ("MOBILE".equals(u) || AuditActivityService.UNKNOWN.equals(u) || AuditChannel.of(u) != null) out.add(u);
        }
        return out;
    }

    private static String join(List<String> v) {
        return v.isEmpty() ? null : String.join(",", v);
    }

    // ---------------------------------------------- legacy demo report pages

    @GetMapping("/registered-users")
    public String showRegisteredUsersPage(Principal principal, Model model) {
        setDisplayDefaults(principal, model);
        return "registered-users";
    }

    @GetMapping("/account-statement")
    public String showAccountStatement(Principal principal, Model model) {
        setDisplayDefaults(principal, model);
        return "account-statement";
    }

    @GetMapping("/portfolio-dashboard")
    public String showPortfolioDashboard(Principal principal, Model model) {
        setDisplayDefaults(principal, model);
        return "portfolio-dashboard";
    }

    @GetMapping("/financial-dashboard")
    public String showFinancialDashboard(Principal principal, Model model) {
        setDisplayDefaults(principal, model);
        return "financial-dashboard";
    }

    // --------------------------------------------------------------- helpers

    private static Feature feature(String key) {
        try {
            return Feature.fromKey(key);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String maskSsn(String ssn) {
        if (ssn == null || ssn.length() < 4) return "Not on file";
        return "***-**-" + ssn.substring(ssn.length() - 4);
    }

    private static BigDecimal parseAmount(String value, String label, List<String> errors) {
        if (value == null || value.isBlank()) return null;
        try {
            BigDecimal v = new BigDecimal(value.trim());
            if (v.signum() < 0) throw new NumberFormatException();
            return v;
        } catch (NumberFormatException e) {
            errors.add(label + " must be a positive number.");
            return null;
        }
    }

    private static LocalDate parseDate(String value, String label, List<String> errors) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            errors.add(label + " must be a date (YYYY-MM-DD).");
            return null;
        }
    }
}
