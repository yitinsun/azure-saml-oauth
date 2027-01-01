package com.yitinsun.registration.config;

import com.yitinsun.registration.api.ProblemWriter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.saml2.provider.service.authentication.OpenSaml5AuthenticationProvider;
import org.springframework.security.saml2.provider.service.authentication.OpenSaml5AuthenticationProvider.ResponseAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

@Configuration
public class SecurityConfig {

    private final SamlAuthorityConverter samlAuthorityConverter;
    private final ObservabilityConfig observability;

    public SecurityConfig(SamlAuthorityConverter samlAuthorityConverter, ObservabilityConfig observability) {
        this.samlAuthorityConverter = samlAuthorityConverter;
        this.observability = observability;
    }

    @Bean
    @Order(1)
    SecurityFilterChain apiSecurityFilterChain(HttpSecurity http) throws Exception {
        http
                .securityMatcher("/api/registrations/**")
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/registrations/admin/**")
                        .hasAuthority("SCOPE_registration.admin")
                        .requestMatchers(HttpMethod.POST, "/api/registrations")
                        .hasAuthority("SCOPE_registration.write")
                        .requestMatchers(HttpMethod.DELETE, "/api/registrations/*")
                        .hasAuthority("SCOPE_registration.write")
                        .anyRequest()
                        .hasAuthority("SCOPE_registration.read"))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, exception) -> {
                            observability.oauthTokenRejected();
                            ProblemWriter.write(
                                    response,
                                    HttpStatus.UNAUTHORIZED,
                                    "Unauthorized",
                                    "Authentication failed");
                        })
                        .accessDeniedHandler((request, response, exception) ->
                                ProblemWriter.write(
                                        response,
                                        HttpStatus.FORBIDDEN,
                                        "Forbidden",
                                        "Insufficient scope")))
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint((request, response, exception) -> {
                            observability.oauthTokenRejected();
                            ProblemWriter.write(
                                    response,
                                    HttpStatus.UNAUTHORIZED,
                                    "Unauthorized",
                                    "Authentication failed");
                        })
                        .accessDeniedHandler((request, response, exception) ->
                                ProblemWriter.write(
                                        response,
                                        HttpStatus.FORBIDDEN,
                                        "Forbidden",
                                        "Insufficient scope")));
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain samlSecurityFilterChain(
            HttpSecurity http,
            OpenSaml5AuthenticationProvider samlAuthenticationProvider) throws Exception {
        RequestMatcher apiMatcher = PathPatternRequestMatcher.withDefaults().matcher("/api/**");
        http
                .csrf(csrf -> csrf.spa())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/api/public/**",
                                "/saml2/**",
                                "/login/saml2/**",
                                "/logout/saml2/**",
                                "/actuator/health",
                                "/actuator/health/liveness",
                                "/actuator/health/readiness",
                                "/v3/api-docs",
                                "/v3/api-docs/**",
                                "/swagger-ui.html",
                                "/swagger-ui/**")
                        .permitAll()
                        .requestMatchers("/api/auth/me")
                        .authenticated()
                        .anyRequest()
                        .permitAll())
                .exceptionHandling(errors -> errors
                        .defaultAuthenticationEntryPointFor(
                                (request, response, exception) ->
                                        ProblemWriter.write(
                                                response,
                                                HttpStatus.UNAUTHORIZED,
                                                "Unauthorized",
                                                "Authentication failed"),
                                apiMatcher)
                        .accessDeniedHandler((request, response, exception) ->
                                ProblemWriter.write(
                                        response,
                                        HttpStatus.FORBIDDEN,
                                        "Forbidden",
                                        "CSRF token missing or invalid")))
                .saml2Login(saml2 -> saml2
                        .authenticationManager(new ProviderManager(samlAuthenticationProvider))
                        .successHandler((request, response, authentication) -> {
                            observability.samlLoginSuccess();
                            response.sendRedirect("/");
                        })
                        .failureHandler((request, response, exception) -> {
                            observability.samlLoginFailure();
                            new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)
                                    .commence(request, response, exception);
                        }))
                .saml2Logout(Customizer.withDefaults())
                .saml2Metadata(Customizer.withDefaults())
                .logout(logout -> logout.logoutSuccessUrl("/"));
        return http.build();
    }

    @Bean
    OpenSaml5AuthenticationProvider samlAuthenticationProvider() {
        ResponseAuthenticationConverter converter = new ResponseAuthenticationConverter();
        converter.setGrantedAuthoritiesConverter(samlAuthorityConverter::convert);
        OpenSaml5AuthenticationProvider provider = new OpenSaml5AuthenticationProvider();
        provider.setResponseAuthenticationConverter(converter);
        return provider;
    }

    private Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter() {
        return jwt -> {
            Collection<GrantedAuthority> authorities = new ArrayList<>();
            for (String scope : scopesOf(jwt).split("\\s+")) {
                if (!scope.isBlank()) {
                    authorities.add(new SimpleGrantedAuthority("SCOPE_" + scope));
                }
            }
            observability.oauthTokenAccepted();
            return new JwtAuthenticationToken(jwt, authorities);
        };
    }

    public static String scopesOf(Jwt jwt) {
        String scp = jwt.getClaimAsString("scp");
        if (scp != null && !scp.isBlank()) {
            return scp;
        }
        Object scope = jwt.getClaim("scope");
        if (scope instanceof String text) {
            return text;
        }
        if (scope instanceof Collection<?> values) {
            return String.join(" ", values.stream().map(String::valueOf).toList());
        }
        List<String> asList = jwt.getClaimAsStringList("scope");
        return asList == null ? "" : String.join(" ", asList);
    }
}
