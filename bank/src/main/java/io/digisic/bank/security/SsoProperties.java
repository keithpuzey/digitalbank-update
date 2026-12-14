package io.digisic.bank.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Single sign-on (OAuth2 / OpenID Connect) settings, normally pointing at the bundled Keycloak.
 * Bound from io.digisic.sso.* (environment: IO_DIGISIC_SSO_*). Off unless io.digisic.sso.enabled=true.
 *
 * The authorization endpoint is opened by the browser, so it uses the public Keycloak URL. The token, user-info and
 * key endpoints are called by the bank itself and may use an internal host name (for example http://keycloak:8080).
 */
@Component
@ConfigurationProperties(prefix = "io.digisic.sso")
public class SsoProperties {
    public static final String REGISTRATION_ID = "keycloak";

    private boolean enabled = false;
    private String label = "Sign in with Keycloak SSO";
    private String clientId = "digitalbank-web";
    private String clientSecret = "digitalbank-secret";
    private String realmUrl = "http://localhost:8080/realms/digitalbank";      // what the browser sees
    private String internalRealmUrl = "";                                       // what the server calls; defaults to realmUrl
    private String adminRole = "digitalbank-admin";
    private String adminConsoleUrl = "http://localhost:8080/admin/master/console/#/digitalbank";

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public String getClientId() { return clientId; }
    public void setClientId(String clientId) { this.clientId = clientId; }
    public String getClientSecret() { return clientSecret; }
    public void setClientSecret(String clientSecret) { this.clientSecret = clientSecret; }
    public String getRealmUrl() { return realmUrl; }
    public void setRealmUrl(String realmUrl) { this.realmUrl = trim(realmUrl); }
    public String getInternalRealmUrl() { return internalRealmUrl; }
    public void setInternalRealmUrl(String internalRealmUrl) { this.internalRealmUrl = trim(internalRealmUrl); }
    public String getAdminRole() { return adminRole; }
    public void setAdminRole(String adminRole) { this.adminRole = adminRole; }
    public String getAdminConsoleUrl() { return adminConsoleUrl; }
    public void setAdminConsoleUrl(String adminConsoleUrl) { this.adminConsoleUrl = adminConsoleUrl; }

    public String serverBase() { return internalRealmUrl == null || internalRealmUrl.isBlank() ? realmUrl : internalRealmUrl; }
    public String authorizationUri() { return realmUrl + "/protocol/openid-connect/auth"; }
    public String tokenUri() { return serverBase() + "/protocol/openid-connect/token"; }
    public String userInfoUri() { return serverBase() + "/protocol/openid-connect/userinfo"; }
    public String jwkSetUri() { return serverBase() + "/protocol/openid-connect/certs"; }
    public String endSessionUri() { return realmUrl + "/protocol/openid-connect/logout"; }

    private static String trim(String s) { return s == null ? "" : s.replaceAll("/+$", ""); }
}
