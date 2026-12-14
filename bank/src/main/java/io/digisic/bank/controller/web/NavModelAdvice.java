package io.digisic.bank.controller.web;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import io.digisic.bank.model.security.Role;
import io.digisic.bank.platform.VerticalDef;
import io.digisic.bank.platform.VerticalRegistry;
import io.digisic.bank.platform.VerticalSettings;

@ControllerAdvice(basePackages = "io.digisic.bank.controller.web")
public class NavModelAdvice {

    @Autowired private VerticalRegistry verticalRegistry;
    @Autowired private VerticalSettings verticalSettings;

    /** The industries shown in the "Demo verticals" menu section (disabled ones are hidden from customers). */
    @ModelAttribute("verticalMenu")
    public List<VerticalDef> verticalMenu() {
        boolean admin = isAdmin();
        List<VerticalDef> out = new ArrayList<>();
        for (VerticalDef v : verticalRegistry.all()) if (admin || verticalSettings.isEnabled(v.key)) out.add(v);
        return out;
    }

    /** Drives visibility of the Admin section in the side menu. */
    @ModelAttribute("isAdmin")
    public boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> Role.ROLE_ADMIN.equals(a.getAuthority()));
    }
}
