package com.lean.techgauge.security;

import com.lean.techgauge.common.PublicEndpoint;
import java.util.Arrays;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Denies unauthenticated access by default. Callers authenticate with an access token
 * ({@code Authorization: Bearer}) issued by {@link AuthController}; the backend keeps no session.
 *
 * <p>CSRF protection is off: another site cannot add the {@code Authorization} header, and the refresh token cookie
 * is {@code SameSite=Strict} and sent only to the login endpoints.
 *
 * <p>Anonymous callers receive 401 from this chain before any method security runs, because every path except the
 * public ones requires authentication. Public endpoints are also marked {@link PublicEndpoint}. They ignore the
 * {@code Authorization} header, so that an expired access token sent along does not block the refresh.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private static final String[] PUBLIC_PATHS = {
            "/actuator/health",
            // Liveness and readiness (AUD U5), without details
            "/actuator/health/liveness",
            "/actuator/health/readiness",
            RefreshTokenCookie.PATH + "/login",
            RefreshTokenCookie.PATH + "/refresh",
            RefreshTokenCookie.PATH + "/logout",
            // Served only when springdoc is enabled (local profile)
            "/v3/api-docs/**",
            "/swagger-ui.html",
            "/swagger-ui/**"
    };

    /**
     * Security failures are passed to the exception resolver so that all errors share one format. Invalid, expired
     * and revoked tokens all receive the same 401 response.
     */
    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver,
            UserTokenAuthenticationConverter tokenConverter) {
        SecurityProblemHandler problemHandler = new SecurityProblemHandler(exceptionResolver);
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(PUBLIC_PATHS).permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .bearerTokenResolver(ignoringPublicPaths())
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(tokenConverter))
                        .authenticationEntryPoint(problemHandler)
                        .accessDeniedHandler(problemHandler))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(problemHandler)
                        .accessDeniedHandler(problemHandler))
                .build();
    }

    private static BearerTokenResolver ignoringPublicPaths() {
        RequestMatcher publicPaths = new OrRequestMatcher(Arrays.stream(PUBLIC_PATHS)
                .map(path -> (RequestMatcher) PathPatternRequestMatcher.withDefaults().matcher(path))
                .toList());
        DefaultBearerTokenResolver tokens = new DefaultBearerTokenResolver();
        return request -> publicPaths.matches(request) ? null : tokens.resolve(request);
    }
}
