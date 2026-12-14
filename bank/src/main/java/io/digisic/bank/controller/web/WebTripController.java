package io.digisic.bank.controller.web;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import io.digisic.bank.platform.*;
import io.digisic.bank.platform.verticals.TripPricing;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * DigiTravel booking flow for flights and trains:
 * choose from and to, pick a service, choose cabin and extras (food, parking, baggage), review a summary, pay, get a confirmation.
 */
@Controller
@RequestMapping("/v/travel/trip")
public class WebTripController extends WebCommonController {

    private static final String VK = "travel";

    @Autowired private VerticalRegistry registry;
    @Autowired private VerticalSettings settings;
    @Autowired private EntityStore store;
    @Autowired private EntityService service;
    @Autowired private DemoDataService demo;

    // ------------------------------------------------------------------ helpers

    private static boolean isFlight(String mode) { return "flight".equals(mode); }
    private static String roleOf(String mode) { return isFlight(mode) ? "flights" : "trains"; }
    private static String svcTable(String mode) { return isFlight(mode) ? "travel_flight" : "travel_train"; }
    private static String bookingEntity(String mode) { return mode + "_booking"; }
    private static String draftKey(String mode) { return "trip.draft." + mode; }

    private VerticalDef prepare(String mode, Principal principal, Authentication auth, HttpSession session, Model model) {
        VerticalDef v = registry.get(VK);
        if (v == null) throw new PlatformException("Unknown demo.", 404);
        if (!PlatformSecurity.isAdmin(auth) && !settings.isEnabled(VK)) throw new PlatformException("This demo is currently unavailable.", 503);
        session.setAttribute("vt.role." + VK, roleOf(mode));
        try { demo.ensureSampleData(VK, principal.getName()); } catch (Exception ignored) { /* never block the page */ }
        setDisplayDefaults(principal, model);
        model.addAttribute("role", v.role(roleOf(mode)));
        model.addAttribute("roleKey", roleOf(mode));
        model.addAttribute("v", v);
        model.addAttribute("vEnabled", settings.isEnabled(VK));
        model.addAttribute("basketCount", 0);
        model.addAttribute("mode", mode);
        model.addAttribute("flight", isFlight(mode));
        model.addAttribute("noun", isFlight(mode) ? "flight" : "train");
        model.addAttribute("nouns", isFlight(mode) ? "Flights" : "Trains");
        return v;
    }

    private Map<String, Object> service(String mode, long id) {
        List<Map<String, Object>> rows = store.jdbc().queryForList("SELECT * FROM " + svcTable(mode) + " WHERE id = ?", id);
        if (rows.isEmpty()) throw new PlatformException("That " + (isFlight(mode) ? "flight" : "train") + " could not be found.", 404);
        Map<String, Object> m = new LinkedHashMap<>();
        rows.get(0).forEach((k, val) -> m.put(k.toLowerCase(), val));
        return m;
    }

    private static Map<String, Object> lower(Map<String, Object> row) {
        Map<String, Object> m = new LinkedHashMap<>();
        row.forEach((k, val) -> m.put(k.toLowerCase(), val));
        return m;
    }

    private void optionLists(String mode, Map<String, Object> svc, Model model) {
        boolean f = isFlight(mode);
        String listed = String.valueOf(svc.get(f ? "cabin" : "coach_class"));
        model.addAttribute("cabinOpts", TripPricing.cabins(f, listed, (BigDecimal) svc.get("price")));
        model.addAttribute("foodOpts", TripPricing.foods(f));
        model.addAttribute("parkingOpts", TripPricing.parking(f));
        model.addAttribute("seatOpts", TripPricing.seats());
        model.addAttribute("bagPrice", TripPricing.bagPrice(f));
        model.addAttribute("listedCabin", listed);
    }

    // --------------------------------------------------------------- 1. search

    @GetMapping("/{mode:flight|train}")
    public String search(@PathVariable String mode, Principal principal, Authentication auth, HttpSession session, Model model) {
        prepare(mode, principal, auth, session, model);
        String t = svcTable(mode);
        String today = LocalDate.now().toString();
        // Only routes that actually have a bookable service: each departure city maps to the destinations reachable from it
        List<java.util.Map<String, Object>> pairs = store.jdbc().queryForList("SELECT DISTINCT from_city, to_city FROM " + t + " WHERE active = 1 AND seats_available > 0 AND depart_date >= '" + today + "' ORDER BY from_city, to_city");
        java.util.Map<String, List<String>> routes = new java.util.LinkedHashMap<>();
        for (java.util.Map<String, Object> r : pairs)
            routes.computeIfAbsent(String.valueOf(r.get("from_city")), k -> new java.util.ArrayList<>()).add(String.valueOf(r.get("to_city")));
        List<String> from = new java.util.ArrayList<>(routes.keySet());
        List<String> to = from.isEmpty() ? new java.util.ArrayList<>() : routes.get(from.get(0));
        model.addAttribute("fromCities", from);
        model.addAttribute("toCities", to);
        model.addAttribute("routes", routes);
        model.addAttribute("step", "search");
        model.addAttribute("pageTitle", isFlight(mode) ? "Find flights" : "Find trains");
        return "vertical/trip";
    }

    // -------------------------------------------------------------- 2. results

    @GetMapping("/{mode:flight|train}/results")
    public String results(@PathVariable String mode, @RequestParam String from, @RequestParam String to, Principal principal, Authentication auth,
                          HttpSession session, Model model) {
        prepare(mode, principal, auth, session, model);
        if (from.equals(to)) throw new PlatformException("Please choose two different cities.");
        List<Map<String, Object>> rows = store.jdbc().queryForList("SELECT * FROM " + svcTable(mode)
                + " WHERE from_city = ? AND to_city = ? AND active = 1 AND seats_available > 0 AND depart_date >= ? ORDER BY depart_date, depart_time",
                from, to, java.sql.Date.valueOf(LocalDate.now()));
        List<Map<String, Object>> out = new java.util.ArrayList<>();
        for (Map<String, Object> r : rows) out.add(lower(r));
        model.addAttribute("rows", out);
        model.addAttribute("from", from);
        model.addAttribute("to", to);
        model.addAttribute("step", "results");
        model.addAttribute("pageTitle", (isFlight(mode) ? "Flights" : "Trains") + " from " + from + " to " + to);
        return "vertical/trip";
    }

    // --------------------------------------------------------------- 3. options

    @GetMapping("/{mode:flight|train}/{id:\\d+}/options")
    public String options(@PathVariable String mode, @PathVariable long id, Principal principal, Authentication auth, HttpSession session, Model model) {
        prepare(mode, principal, auth, session, model);
        Map<String, Object> svc = service(mode, id);
        @SuppressWarnings("unchecked") Map<String, String> draft = (Map<String, String>) session.getAttribute(draftKey(mode));
        Map<String, String> values = draft != null && String.valueOf(id).equals(draft.get("service_id")) ? new LinkedHashMap<>(draft) : new LinkedHashMap<>();
        values.putIfAbsent("travelers", "1");
        values.putIfAbsent("trip", isFlight(mode) ? "One way" : "Single");
        values.putIfAbsent("lead_passenger", fullName(principal.getName()));
        model.addAttribute("svc", svc);
        model.addAttribute("values", values);
        optionLists(mode, svc, model);
        model.addAttribute("step", "options");
        model.addAttribute("pageTitle", "Your " + (isFlight(mode) ? "flight" : "train") + " from " + svc.get("from_city") + " to " + svc.get("to_city"));
        return "vertical/trip";
    }

    // --------------------------------------------------------------- 4. summary

    @PostMapping("/{mode:flight|train}/{id:\\d+}/summary")
    public String toSummary(@PathVariable String mode, @PathVariable long id, @RequestParam Map<String, String> form, HttpSession session, RedirectAttributes flash) {
        Map<String, Object> svc = service(mode, id);
        Map<String, String> draft = new LinkedHashMap<>(form);
        draft.remove("_csrf");
        draft.put("service_id", String.valueOf(id));
        try {
            if (draft.getOrDefault("lead_passenger", "").trim().isEmpty()) throw new PlatformException("Please enter the lead passenger's name.");
            TripPricing.Quote q = TripPricing.quote(isFlight(mode), svc, new LinkedHashMap<String, Object>(draft));
            if (q.pax > ((Number) svc.get("seats_available")).intValue())
                throw new PlatformException("Only " + svc.get("seats_available") + " seat(s) left on this " + mode + ".");
        } catch (PlatformException ex) {
            session.setAttribute(draftKey(mode), draft);
            flash.addFlashAttribute(MODEL_ATT_ERROR_MSG, ex.getMessage());
            return "redirect:/v/travel/trip/" + mode + "/" + id + "/options";
        }
        session.setAttribute(draftKey(mode), draft);
        return "redirect:/v/travel/trip/" + mode + "/summary";
    }

    private Map<String, String> draft(String mode, HttpSession session) {
        @SuppressWarnings("unchecked") Map<String, String> d = (Map<String, String>) session.getAttribute(draftKey(mode));
        if (d == null) throw new PlatformException("Your booking has expired. Please start again.", 410);
        return d;
    }

    @GetMapping("/{mode:flight|train}/summary")
    public String summary(@PathVariable String mode, Principal principal, Authentication auth, HttpSession session, Model model) {
        prepare(mode, principal, auth, session, model);
        Map<String, String> d = draft(mode, session);
        Map<String, Object> svc = service(mode, Long.parseLong(d.get("service_id")));
        model.addAttribute("svc", svc);
        model.addAttribute("values", d);
        model.addAttribute("q", TripPricing.quote(isFlight(mode), svc, new LinkedHashMap<String, Object>(d)));
        model.addAttribute("step", "summary");
        model.addAttribute("pageTitle", "Review your booking");
        return "vertical/trip";
    }

    // --------------------------------------------------------------- 5. payment

    @GetMapping("/{mode:flight|train}/payment")
    public String payment(@PathVariable String mode, Principal principal, Authentication auth, HttpSession session, Model model) {
        prepare(mode, principal, auth, session, model);
        Map<String, String> d = draft(mode, session);
        Map<String, Object> svc = service(mode, Long.parseLong(d.get("service_id")));
        model.addAttribute("svc", svc);
        model.addAttribute("q", TripPricing.quote(isFlight(mode), svc, new LinkedHashMap<String, Object>(d)));
        if (!model.containsAttribute("pay")) {
            @SuppressWarnings("unchecked") Map<String, String> saved = (Map<String, String>) session.getAttribute("trip.remember");
            Map<String, String> pay = saved != null ? new LinkedHashMap<>(saved) : new LinkedHashMap<>();
            profileDefaults(principal.getName(), pay);
            pay.putIfAbsent("expMonth", String.valueOf(LocalDate.now().getMonthValue()));
            pay.putIfAbsent("expYear", String.valueOf(LocalDate.now().getYear() + 2));
            model.addAttribute("pay", pay);
        }
        model.addAttribute("step", "payment");
        model.addAttribute("pageTitle", "Payment");
        return "vertical/trip";
    }

    /** Fills billing details from the signed-in user's profile (anything "Remember me" already saved wins). */
    private void profileDefaults(String username, Map<String, String> pay) {
        try {
            List<Map<String, Object>> rows = store.jdbc().queryForList("SELECT p.first_name, p.last_name, p.address, p.locality, p.region, p.postal_code "
                    + "FROM users u JOIN user_profile p ON u.profile_id = p.id WHERE u.username = ?", username);
            if (rows.isEmpty()) return;
            Map<String, Object> r = lower(rows.get(0));
            String name = (nz(r.get("first_name")) + " " + nz(r.get("last_name"))).trim();
            if (!name.isEmpty()) { pay.putIfAbsent("name", name); pay.putIfAbsent("nameOnCard", name); }
            if (!nz(r.get("address")).isEmpty()) pay.putIfAbsent("address", nz(r.get("address")));
            if (!nz(r.get("locality")).isEmpty()) pay.putIfAbsent("city", nz(r.get("locality")));
            if (!nz(r.get("region")).isEmpty()) pay.putIfAbsent("state", nz(r.get("region")));
            if (!nz(r.get("postal_code")).isEmpty()) pay.putIfAbsent("zip", nz(r.get("postal_code")));
        } catch (Exception ignored) { /* the form simply stays empty */ }
    }

    /** The user's first and last name from their profile, falling back to the sign-in name. */
    private String fullName(String username) {
        Map<String, String> p = new LinkedHashMap<>();
        profileDefaults(username, p);
        return p.getOrDefault("name", username);
    }

    private static String nz(Object o) { return o == null ? "" : String.valueOf(o).trim(); }

    @PostMapping("/{mode:flight|train}/pay")
    public String pay(@PathVariable String mode, @RequestParam Map<String, String> form, Principal principal, Authentication auth, HttpSession session,
                      RedirectAttributes flash) {
        Map<String, String> d = draft(mode, session);
        Map<String, String> pay = new LinkedHashMap<>(form);
        pay.remove("_csrf");
        String card = pay.getOrDefault("cardNumber", "").replaceAll("[\\s-]", "");
        try {
            for (String req : new String[] { "name", "address", "city", "state", "zip", "nameOnCard" })
                if (pay.getOrDefault(req, "").trim().isEmpty()) throw new PlatformException("Please complete every billing and card field.");
            if (!card.matches("\\d{13,19}") || !luhn(card)) throw new PlatformException("That card number is not valid. For the demo use 4111 1111 1111 1111.");
            int m, y;
            try { m = Integer.parseInt(pay.getOrDefault("expMonth", "")); y = Integer.parseInt(pay.getOrDefault("expYear", "")); }
            catch (NumberFormatException e) { throw new PlatformException("Please enter the card expiry month and year as numbers."); }
            LocalDate now = LocalDate.now();
            if (m < 1 || m > 12 || y < now.getYear() || (y == now.getYear() && m < now.getMonthValue())) throw new PlatformException("That card has expired.");
        } catch (PlatformException ex) {
            pay.remove("cardNumber");
            flash.addFlashAttribute("pay", pay);
            flash.addFlashAttribute(MODEL_ATT_ERROR_MSG, ex.getMessage());
            return "redirect:/v/travel/trip/" + mode + "/payment";
        }
        if ("on".equals(pay.get("remember"))) {
            Map<String, String> keep = new LinkedHashMap<>(pay);
            keep.remove("cardNumber"); keep.remove("expMonth"); keep.remove("expYear");
            session.setAttribute("trip.remember", keep);
        }

        Map<String, Object> params = new LinkedHashMap<>(d);
        params.remove("service_id");
        params.put(isFlight(mode) ? "flight_id" : "train_id", Long.parseLong(d.get("service_id")));
        long bookingId;
        try {
            bookingId = service.create(VK, bookingEntity(mode), params, principal.getName(), PlatformSecurity.isAdmin(auth), roleOf(mode));
        } catch (PlatformException ex) {
            flash.addFlashAttribute("pay", pay);
            flash.addFlashAttribute(MODEL_ATT_ERROR_MSG, ex.getMessage());
            return "redirect:/v/travel/trip/" + mode + "/payment";
        }
        String type = pay.getOrDefault("cardType", "Visa");
        String paymentRef = String.valueOf(System.currentTimeMillis());
        String auth6 = String.valueOf(100000 + new java.security.SecureRandom().nextInt(900000));
        store.jdbc().update("UPDATE " + (isFlight(mode) ? "travel_flight_booking" : "travel_train_booking")
                + " SET card_type = ?, card_last4 = ?, auth_code = ?, payment_ref = ? WHERE id = ?",
                type.length() > 12 ? type.substring(0, 12) : type, card.substring(card.length() - 4), auth6, paymentRef, bookingId);
        session.removeAttribute(draftKey(mode));
        flash.addFlashAttribute("expiry", String.format("%02d / %s", Integer.parseInt(pay.get("expMonth")), pay.get("expYear")));
        return "redirect:/v/travel/trip/" + mode + "/confirmation/" + bookingId;
    }

    private static boolean luhn(String n) {
        int sum = 0;
        boolean alt = false;
        for (int i = n.length() - 1; i >= 0; i--) {
            int d = n.charAt(i) - '0';
            if (alt) { d *= 2; if (d > 9) d -= 9; }
            sum += d;
            alt = !alt;
        }
        return sum % 10 == 0;
    }

    // ----------------------------------------------------------- 6. confirmation

    @GetMapping("/{mode:flight|train}/confirmation/{id:\\d+}")
    public String confirmation(@PathVariable String mode, @PathVariable long id, Principal principal, Authentication auth, HttpSession session, Model model) {
        prepare(mode, principal, auth, session, model);
        List<Map<String, Object>> rows = store.jdbc().queryForList("SELECT * FROM " + (isFlight(mode) ? "travel_flight_booking" : "travel_train_booking")
                + " WHERE id = ? AND username = ?", id, principal.getName());
        if (rows.isEmpty()) throw new PlatformException("Booking not found.", 404);
        Map<String, Object> b = lower(rows.get(0));
        Map<String, Object> svc = service(mode, ((Number) b.get(isFlight(mode) ? "flight_id" : "train_id")).longValue());
        model.addAttribute("b", b);
        model.addAttribute("svc", svc);
        model.addAttribute("bookingId", id);
        model.addAttribute("step", "confirmation");
        model.addAttribute("pageTitle", "Thank you for your purchase");
        return "vertical/trip";
    }

    @ExceptionHandler(PlatformException.class)
    public String handle(PlatformException ex, Principal principal, Model model, HttpServletResponse res) {
        VerticalDef vd = registry.get(VK);
        if (vd != null) { model.addAttribute("v", vd); model.addAttribute("basketCount", 0); }
        res.setStatus(ex.getStatus() >= 400 ? ex.getStatus() : HttpStatus.BAD_REQUEST.value());
        if (principal != null) setDisplayDefaults(principal, model);
        model.addAttribute("message", ex.getMessage());
        model.addAttribute("status", ex.getStatus());
        model.addAttribute("pageTitle", "Sorry");
        return "vertical/message";
    }
}
