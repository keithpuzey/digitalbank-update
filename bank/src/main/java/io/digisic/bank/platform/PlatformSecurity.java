package io.digisic.bank.platform;

import org.springframework.security.core.Authentication;

import io.digisic.bank.model.security.Role;

public final class PlatformSecurity {
    private PlatformSecurity() {}

    public static boolean isAdmin(Authentication a) {
        return a != null && a.getAuthorities().stream().anyMatch(g -> Role.ROLE_ADMIN.equals(g.getAuthority()));
    }
}
