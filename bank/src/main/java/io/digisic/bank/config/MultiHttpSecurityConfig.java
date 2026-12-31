package io.digisic.bank.config;

import io.digisic.bank.controller.UserController;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import io.digisic.bank.security.JwtTokenFilterConfigurer;
import io.digisic.bank.security.JwtTokenProvider;
import io.digisic.bank.security.RoleBasedLoginSuccessHandler;
import io.digisic.bank.service.AuditService;
import io.digisic.bank.util.Constants;
import io.digisic.bank.util.Patterns;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity // Replaces EnableGlobalMethodSecurity
public class MultiHttpSecurityConfig {

    private static final String[] PUBLIC = {
            Constants.URI_WEBJARS_RES, 
            Constants.URI_CSS_RES, 
            Constants.URI_SCSS_RES, 
            Constants.URI_FONTS_RES, 
            Constants.URI_JS_RES, 
            Constants.URI_IMAGES_RES, 
            Constants.URI_REGISTER, 
            Constants.URI_ABOUT_RES, 
            Constants.URI_CONTACT_RES, 
            Constants.URI_ERROR_RES,
            Constants.URI_ROOT,
            "/demo", "/demo/**", "/demos", "/demos/**", "/img/**", "/policy", "/policy/**",
            Constants.URI_SIGNUP,
            Constants.URI_H2_CONSOLE,
            Constants.URI_SWAGGER_UI,
            Constants.URI_SWAGGER_V2,
            Constants.URI_SWAGGER_RES,
            Constants.URI_SWAGGER_CONF,
            Constants.URI_MANAGER_RES,
            Constants.URI_FAVICON_RES,
            Constants.URI_QUERY_DB,
            Constants.URI_QUERY_USER
    };

    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    @Bean
    public BCryptPasswordEncoder encoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }

    // --- API Security Configuration (Order 1) ---
    @Bean
    @Order(1)
public SecurityFilterChain apiFilterChain(HttpSecurity http, JwtTokenProvider jwtTokenProvider) throws Exception {
    http
        .securityMatcher(Constants.URI_API_ALL) 
        .csrf(csrf -> csrf.disable())
        .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(auth -> auth
            // 1. Specific Public Endpoints
            .requestMatchers("/swagger-ui/**", "/v3/api-docs/**").permitAll()
            .requestMatchers(HttpMethod.POST, Constants.URI_API_AUTH).permitAll()
            .requestMatchers(HttpMethod.POST, "/api/v1/auth/oauth2", "/api/v1/auth/sso", "/api/v1/auth/handoff").permitAll()
            .requestMatchers(HttpMethod.GET, "/api/v1/auth/options").permitAll()
            .requestMatchers(HttpMethod.GET, "/api/v1/verticals/public", "/api/v1/version").permitAll()
            .requestMatchers(HttpMethod.POST, UserController.URI_API_REGISTER).permitAll()
            .requestMatchers(HttpMethod.GET, Constants.URI_API_HEALTHCHECK).permitAll()
            
            // 2. Specific Role Requirements
            .requestMatchers(Constants.URI_API_ALL).hasRole(Patterns.ROLE_API)
            
            // 3. Catch-all (MUST BE LAST)
            .anyRequest().authenticated()
        )
        // JSON 403 instead of forwarding to the auth URL (which answered GETs with a confusing 405)
        .exceptionHandling(ex -> ex
            // No token: 401 so clients know to sign in
            .authenticationEntryPoint((request, response, authException) -> {
                response.setStatus(HttpStatus.UNAUTHORIZED.value());
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.getWriter().write("{\"status\":401,\"error\":\"Unauthorized\",\"message\":\"Authentication required.\"}");
            })
            .accessDeniedHandler((request, response, denied) -> {
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"status\":403,\"error\":\"Forbidden\",\"message\":\"Access denied.\"}");
        }))
        .with(new JwtTokenFilterConfigurer(jwtTokenProvider), Customizer.withDefaults());

    return http.build();
}

 // --- Form Login Security Configuration (Default Order) ---
    @Bean
    public SecurityFilterChain formFilterChain(HttpSecurity http, AuditService auditService, io.digisic.bank.platform.VerticalRegistry verticalRegistry,
                                              io.digisic.bank.security.SsoProperties sso, io.digisic.bank.security.SsoUserService ssoUsers,
                                              org.springframework.beans.factory.ObjectProvider<org.springframework.security.oauth2.client.registration.ClientRegistrationRepository> clients,
                                              io.digisic.bank.feature.FeatureFlagService featureFlags,
                                              @Value("${io.digisic.correlation.login-csrf:true}") boolean correlationLoginCsrf,
                                              @Value("${io.digisic.security.admin-csrf:true}") boolean adminCsrf,
                                              @Value("${io.digisic.max.sessions}") String propMaxSessions) throws Exception {
        
        final Logger LOG = LoggerFactory.getLogger("FormLoginConfig");
        
        // 1. Calculate the value first
        int tempMaxSessions = -1;
        try { 
            tempMaxSessions = Integer.parseInt(propMaxSessions); 
        } catch (Exception e) {
            LOG.warn("Invalid max sessions property, defaulting to unlimited");
        }
        
        // 2. Assign to a FINAL variable so the lambda can use it
        final int finalMaxSessions = tempMaxSessions;
        
        LOG.info("Max Sessions per user: " + (finalMaxSessions > 0 ? finalMaxSessions : "unlimited"));

        final io.digisic.bank.security.VerticalLoginSupport verticals = new io.digisic.bank.security.VerticalLoginSupport(verticalRegistry);

        // The app's own CSRF filter (see CorrelationCsrfFilter) always protects the back office and the personal My demo / Notify admins pages,
        // and protects the rest of the site only in Correlation mode, so recorded test scripts keep working.
        LOG.info("Always-on CSRF protection for /admin, /my-demo and /notify-admin: " + (adminCsrf ? "on" : "off"));
        http
            .csrf(csrf -> csrf.disable())
            .addFilterAfter(new io.digisic.bank.security.CorrelationCsrfFilter(featureFlags, correlationLoginCsrf, adminCsrf),
                    org.springframework.security.web.context.SecurityContextHolderFilter.class)
            .cors(cors -> cors.disable())
            .headers(headers -> headers.frameOptions(frame -> frame.disable()))
            .exceptionHandling(ex -> ex.authenticationEntryPoint(verticals.entryPoint()))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(PUBLIC).permitAll()
                .requestMatchers("/v/*/login").permitAll()
                .requestMatchers("/ext", "/ext/**").permitAll()
                .requestMatchers("/contact").permitAll()
                .requestMatchers("/login", "/oauth2/**", "/login/oauth2/**").permitAll()
                .requestMatchers("/login-options", "/login-options/**", "/idp", "/idp/**").permitAll()
                .requestMatchers("/admin/**").hasRole(Patterns.ROLE_ADMIN)
                .requestMatchers("/my-demo", "/my-demo/**").hasAnyRole(Patterns.ROLE_USER, Patterns.ROLE_ADMIN)
                .requestMatchers("/notify-admin", "/notify-admin/**").hasAnyRole(Patterns.ROLE_USER, Patterns.ROLE_ADMIN)
                .anyRequest().hasRole(Patterns.ROLE_USER)
            )
            .formLogin(form -> form
                .loginPage(Constants.URI_LOGIN)
                .failureHandler(verticals.failureHandler())
                .successHandler(new RoleBasedLoginSuccessHandler(auditService, verticals))
                .permitAll()
            )
            .logout(logout -> logout
                .logoutRequestMatcher(new AntPathRequestMatcher(Constants.URI_LOGOUT))
                .addLogoutHandler(io.digisic.bank.security.SsoLoginHandlers.captureIdToken())
                .logoutSuccessHandler(sso.isEnabled()
                        ? io.digisic.bank.security.SsoLoginHandlers.logout(sso, verticals.logoutHandler())
                        : verticals.logoutHandler())
                .deleteCookies(Constants.COO_JSESSION_ID)
                .permitAll()
            )
            .rememberMe(rm -> rm
                .key(Constants.COO_REMEBER_ME)
                .tokenValiditySeconds(86400)
            )
            .sessionManagement(session -> {
                session.sessionCreationPolicy(SessionCreationPolicy.ALWAYS);
                // 0 or less = unlimited concurrent logins per username (needed for load tests sharing one account)
                if (finalMaxSessions > 0) {
                    session.maximumSessions(finalMaxSessions).maxSessionsPreventsLogin(true);
                }
            });

        if (sso.isEnabled() && clients.getIfAvailable() != null) {
            LOG.info("Single sign-on enabled (Keycloak realm {})", sso.getRealmUrl());
            http.oauth2Login(o -> o
                .clientRegistrationRepository(clients.getObject())
                .loginPage(Constants.URI_LOGIN)
                .successHandler(io.digisic.bank.security.SsoLoginHandlers.success(ssoUsers, auditService,
                        new RoleBasedLoginSuccessHandler(auditService, verticals)))
                .failureHandler(io.digisic.bank.security.SsoLoginHandlers.failure(auditService)));
        }

        return http.build();
    }
}