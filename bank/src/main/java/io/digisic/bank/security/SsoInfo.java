package io.digisic.bank.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Template access to the SSO settings as @sso (used by the login page to decide whether to show the SSO button). */
@Component("sso")
public class SsoInfo {
    @Autowired private SsoProperties props;
    public boolean isEnabled() { return props.isEnabled(); }
    public String getLabel() { return props.getLabel(); }
    public String getStartUrl() { return "/oauth2/authorization/" + SsoProperties.REGISTRATION_ID; }
}
