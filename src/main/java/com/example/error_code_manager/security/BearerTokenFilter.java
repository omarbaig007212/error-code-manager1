package com.example.error_code_manager.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.security.MessageDigest;
import java.util.List;

/**
 * Validates the {@code Authorization: Bearer <token>} header on every request.
 *
 * <p>Behaviour by HTTP method:
 * <ul>
 *   <li><b>GET</b> — skipped entirely; any GET request is permitted without a token.</li>
 *   <li><b>POST / PUT / DELETE (and any other mutating method)</b> — the header is
 *       inspected. If the token matches the configured secret, a Spring Security
 *       {@code Authentication} is placed in the context and the request proceeds.
 *       If the token is absent or wrong, the context stays empty and Spring Security's
 *       {@code AuthenticationEntryPoint} (ApiAuthEntryPoint) returns HTTP 401.</li>
 * </ul>
 *
 * <p>The expected token is injected from {@code app.security.api-token} in
 * {@code application.properties}, so it can be overridden per environment without
 * recompiling.
 */
public class BearerTokenFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final String expectedToken;

    public BearerTokenFilter(String expectedToken) {
        this.expectedToken = expectedToken;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest  request,
                                    HttpServletResponse response,
                                    FilterChain         chain)
            throws ServletException, IOException {

        // GET requests are read-only and always permitted without a token.
        if ("GET".equalsIgnoreCase(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }

        // For all other methods, look for a valid Bearer token.
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);

        if (header != null && header.startsWith(BEARER_PREFIX)) {
            String token = header.substring(BEARER_PREFIX.length()).trim();
            if (MessageDigest.isEqual(expectedToken.getBytes(), token.getBytes())) {
                // Token is valid — set an authenticated principal in the context.
                // The principal name "api-client" is informational (logged in audit trails).
                var auth = new UsernamePasswordAuthenticationToken(
                        "api-client",
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_API"))
                );
                SecurityContextHolder.getContext().setAuthentication(auth);
            }
            // If token doesn't match, we simply don't set authentication.
            // Spring Security will reject the request with 401 via ApiAuthEntryPoint.
        }

        chain.doFilter(request, response);
    }
}
