package io.digisic.bank.platform;

import java.io.IOException;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Keeps My demo (web pages and API) to users who have the My demo role. Everyone else is sent to the request page or gets HTTP 403. */
public class MyDemoAccessInterceptor implements HandlerInterceptor {

    private final MyDemoAccess access;

    public MyDemoAccessInterceptor(MyDemoAccess access) { this.access = access; }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws IOException {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        String user = a == null || !a.isAuthenticated() || "anonymousUser".equals(a.getName()) ? null : a.getName();
        if (user != null && access.has(user)) return true;
        String path = req.getRequestURI().substring(req.getContextPath().length());
        if (path.startsWith("/api/")) {
            res.setStatus(403);
            res.setContentType("application/json");
            res.getWriter().write("{\"status\":403,\"message\":\"My demo is only available to approved Perforce internal users. Ask an administrator for access.\"}");
            return false;
        }
        res.sendRedirect(req.getContextPath() + "/my-demo/access");
        return false;
    }
}
