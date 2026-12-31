package io.digisic.bank.platform;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The built-in simulators over HTTP, with no sign-in. They let a recording proxy or a test script talk to the same
 * services the demos use, so a service can be recorded here and then virtualized.
 */
@RestController
@RequestMapping("/ext")
public class ExtController {

    @GetMapping
    public Map<String, Object> index() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("note", "Built-in simulators of the services the demos call. POST JSON to the paths below.");
        List<Map<String, String>> ops = List.of(
                Map.of("path", "/ext/payments/authorize", "body", "{reference, amount, currency, customer, source}", "result", "APPROVED or DECLINED (amount cents .13, or over 5000)"),
                Map.of("path", "/ext/payments/refund", "body", "{reference, amount, currency, customer, source}", "result", "REFUNDED"),
                Map.of("path", "/ext/identity/verify", "body", "{fullName, customer, source}", "result", "VERIFIED, MANUAL_REVIEW (name contains REVIEW) or REJECTED (name contains FAIL)"),
                Map.of("path", "/ext/eligibility/check", "body", "{customer, reference, source}", "result", "ELIGIBLE or NOT_ELIGIBLE (customer contains 'uninsured')"),
                Map.of("path", "/ext/dispatch/assign", "body", "{reference, address, customer, source}", "result", "ASSIGNED with courier and etaMinutes"));
        m.put("operations", ops);
        return m;
    }

    @PostMapping("/payments/authorize") public Map<String, Object> authorize(@RequestBody Map<String, Object> b) { return ExtSimulators.handle("/payments/authorize", b); }
    @PostMapping("/payments/refund") public Map<String, Object> refund(@RequestBody Map<String, Object> b) { return ExtSimulators.handle("/payments/refund", b); }
    @PostMapping("/identity/verify") public Map<String, Object> identity(@RequestBody Map<String, Object> b) { return ExtSimulators.handle("/identity/verify", b); }
    @PostMapping("/eligibility/check") public Map<String, Object> eligibility(@RequestBody Map<String, Object> b) { return ExtSimulators.handle("/eligibility/check", b); }
    @PostMapping("/dispatch/assign") public Map<String, Object> dispatch(@RequestBody Map<String, Object> b) { return ExtSimulators.handle("/dispatch/assign", b); }
}
