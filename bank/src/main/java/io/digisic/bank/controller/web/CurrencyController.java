package io.digisic.bank.controller.web;

import java.net.URI;
import java.security.Principal;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import io.digisic.bank.service.AuditService;
import io.digisic.bank.service.CurrencyService;

@Controller
public class CurrencyController {

    @Autowired private CurrencyService currencyService;
    @Autowired private AuditService auditService;

    /** Saves the display currency and returns to the page the user was on. */
    @PostMapping("/user/currency")
    public String setCurrency(Principal principal, HttpServletRequest request, @RequestParam String code) {
        try {
            CurrencyService.Ccy c = currencyService.setPreference(principal.getName(), code);
            auditService.record(AuditService.CURRENCY_PREFERENCE, c.name(), null);
        } catch (IllegalArgumentException ignored) {
            // unknown code: keep the current preference
        }
        return "redirect:" + safeReturnPath(request);
    }

    /* Only redirect back to a page inside this application (avoids open redirects). */
    private static String safeReturnPath(HttpServletRequest request) {
        String referer = request.getHeader("Referer");
        String ctx = request.getContextPath();
        if (referer != null) {
            try {
                URI uri = URI.create(referer);
                String path = uri.getRawPath();
                if (path != null && path.startsWith(ctx + "/") && !path.startsWith(ctx + "/user/currency")
                        && (uri.getHost() == null || uri.getHost().equalsIgnoreCase(request.getServerName()))) {
                    String rel = path.substring(ctx.length());
                    return uri.getRawQuery() == null ? rel : rel + "?" + uri.getRawQuery();
                }
            } catch (IllegalArgumentException ignored) {
                // fall through to home
            }
        }
        return "/home";
    }
}
