package io.digisic.bank.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.IdTokenClaimNames;

/**
 * Registers Keycloak as the OAuth2 / OIDC provider. Endpoints are given explicitly (rather than discovered from an
 * issuer URL) so the bank still starts when Keycloak is not up yet.
 */
@Configuration
public class SsoConfig {

    @Bean
    @ConditionalOnProperty(prefix = "io.digisic.sso", name = "enabled", havingValue = "true")
    public ClientRegistrationRepository ssoClientRegistrations(SsoProperties p) {
        ClientRegistration keycloak = ClientRegistration.withRegistrationId(SsoProperties.REGISTRATION_ID)
                .clientName("Keycloak")
                .clientId(p.getClientId())
                .clientSecret(p.getClientSecret())
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .scope("openid", "profile", "email")
                .authorizationUri(p.authorizationUri())
                .tokenUri(p.tokenUri())
                .userInfoUri(p.userInfoUri())
                .userNameAttributeName(IdTokenClaimNames.SUB)
                .jwkSetUri(p.jwkSetUri())
                .build();
        return new InMemoryClientRegistrationRepository(keycloak);
    }
}
