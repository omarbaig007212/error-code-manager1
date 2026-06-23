package com.example.error_code_manager.config;

import com.example.error_code_manager.security.ApiAuthEntryPoint;
import com.example.error_code_manager.security.BearerTokenFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Configures Bearer-token authentication for all mutating HTTP methods.
 *
 * <h3>Rules</h3>
 * <ul>
 *   <li>GET on any path — always permitted, no token required (the UI reads data).</li>
 *   <li>Static frontend resources — always permitted.</li>
 *   <li>Swagger UI, API docs, H2 console, Actuator — always permitted.</li>
 *   <li>POST / PUT / DELETE (and any other method not listed above) — require a valid
 *       {@code Authorization: Bearer <token>} header.  Missing or incorrect token → 401.</li>
 * </ul>
 *
 * <h3>Token configuration</h3>
 * The expected token comes from {@code app.security.api-token} in
 * {@code application.properties}.  Override it via the {@code ECM_API_TOKEN}
 * environment variable (already wired in {@code application-prod.properties} and
 * {@code docker-compose.yml}) without recompiling.
 *
 * <h3>What is intentionally disabled</h3>
 * <ul>
 *   <li><b>CSRF</b> — disabled because our clients are scripts and the Swagger UI,
 *       not browser forms.  Bearer tokens are not susceptible to CSRF attacks.</li>
 *   <li><b>Sessions</b> — disabled (STATELESS); every request must carry its own token.</li>
 *   <li><b>Default login page</b> — suppressed by excluding
 *       {@code UserDetailsServiceAutoConfiguration} in the main class.</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Value("${app.security.api-token}")
    private String apiToken;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            // CSRF not needed — token-based, stateless API
            .csrf(AbstractHttpConfigurer::disable)

            // No sessions — each request is independently authenticated by its token
            .sessionManagement(sm ->
                sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

            // H2 console uses <iframe> internally; allow same-origin frames
            .headers(h -> h.frameOptions(fo -> fo.sameOrigin()))

            .authorizeHttpRequests(auth -> auth
                // ── Always open ──────────────────────────────────────────────
                // All GET requests — the UI reads data without a token
                .requestMatchers(HttpMethod.GET).permitAll()
                // Swagger UI and OpenAPI spec
                .requestMatchers(
                    "/swagger-ui/**",
                    "/swagger-ui.html",
                    "/api-docs/**",
                    "/v3/api-docs/**"
                ).permitAll()
                // H2 browser console (dev only — disabled in prod profile)
                .requestMatchers("/h2-console/**").permitAll()
                // Spring Boot Actuator health / info
                .requestMatchers("/actuator/**").permitAll()
                // Static frontend files (index.html, css, js)
                .requestMatchers("/", "/index.html", "/css/**", "/js/**").permitAll()

                // ── Everything else needs a valid Bearer token ────────────────
                // This covers POST, PUT, DELETE, PATCH on /api/**
                .anyRequest().authenticated()
            )

            // Our token-validation filter runs before Spring's form-login filter
            .addFilterBefore(
                new BearerTokenFilter(apiToken),
                UsernamePasswordAuthenticationFilter.class
            )

            // Return JSON 401 instead of an HTML redirect to a login page
            .exceptionHandling(ex ->
                ex.authenticationEntryPoint(new ApiAuthEntryPoint())
            );

        return http.build();
    }
}
