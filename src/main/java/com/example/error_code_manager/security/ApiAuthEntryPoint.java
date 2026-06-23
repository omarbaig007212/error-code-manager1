package com.example.error_code_manager.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Returned whenever Spring Security rejects a request because no valid Bearer
 * token was presented.  Produces a JSON body that is consistent with the rest of
 * the API's {@link com.example.error_code_manager.exception.ApiErrorResponse}
 * format rather than Spring Security's default HTML redirect/error page.
 *
 * <p>Example response body:
 * <pre>
 * {
 *   "status": 401,
 *   "error": "Unauthorized",
 *   "message": "A valid Bearer token is required for POST/PUT/DELETE operations.",
 *   "hint": "Add header: Authorization: Bearer <your-token>",
 *   "timestamp": "2026-06-13 10:00:00"
 * }
 * </pre>
 */
public class ApiAuthEntryPoint implements AuthenticationEntryPoint {

    private static final DateTimeFormatter FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Override
    public void commence(HttpServletRequest       request,
                         HttpServletResponse      response,
                         AuthenticationException  authException)
            throws IOException {

        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");

        String timestamp = LocalDateTime.now().format(FMT);
        String body = String.format(
            "{\"status\":401,\"error\":\"Unauthorized\"," +
            "\"message\":\"A valid Bearer token is required for POST/PUT/DELETE operations.\"," +
            "\"hint\":\"Add header:  Authorization: Bearer <your-token>\"," +
            "\"timestamp\":\"%s\"}",
            timestamp
        );

        response.getWriter().write(body);
    }
}
