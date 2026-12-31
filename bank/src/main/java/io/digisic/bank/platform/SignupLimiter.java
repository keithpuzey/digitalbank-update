package io.digisic.bank.platform;

import java.util.Date;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.digisic.bank.service.GeoLocationService;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Caps how many accounts one IP address can register per hour (web sign-up and /api/v1/register).
 * io.digisic.platform.signup.max-per-hour, default 50; 0 turns the cap off.
 * The address is the first X-Forwarded-For hop (as in the audit log), so the proxy in front must set that header itself.
 */
@Service
public class SignupLimiter {

    public static final String MESSAGE = "Too many accounts have been registered from your network address in the last hour. Please try again later.";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private GeoLocationService geo;
    @Value("${io.digisic.platform.signup.max-per-hour:50}") private int max;

    public int max() { return max; }

    /** True when this request's address has already registered the maximum in the last hour. */
    @Transactional(readOnly = true)
    public boolean exceeded(HttpServletRequest req) {
        if (max <= 0) return false;
        String ip = geo.clientIp(req);
        if (ip == null) return false;
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM platform_signup_log WHERE ip = ? AND created_at >= ?", Integer.class,
                ip, new Date(System.currentTimeMillis() - 3600_000L));
        return n != null && n >= max;
    }

    /** Call after an account was created. */
    @Transactional
    public void record(HttpServletRequest req) {
        if (max <= 0) return;
        String ip = geo.clientIp(req);
        if (ip == null) return;
        jdbc.update("INSERT INTO platform_signup_log (ip, created_at) VALUES (?,?)", ip, new Date());
        // keep the table small: forget anything older than a day
        jdbc.update("DELETE FROM platform_signup_log WHERE created_at < ?", new Date(System.currentTimeMillis() - 24L * 3600_000L));
    }
}
