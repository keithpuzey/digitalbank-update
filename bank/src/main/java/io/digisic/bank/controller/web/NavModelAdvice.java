package io.digisic.bank.controller.web;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import io.digisic.bank.model.security.Role;

@ControllerAdvice(basePackages = "io.digisic.bank.controller.web")
public class NavModelAdvice {

    /** Drives visibility of the Admin section in the side menu. */
    @ModelAttribute("isAdmin")
    public boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> Role.ROLE_ADMIN.equals(a.getAuthority()));
    }
}
