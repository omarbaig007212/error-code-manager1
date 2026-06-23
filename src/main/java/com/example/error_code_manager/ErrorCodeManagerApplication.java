package com.example.error_code_manager;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;

/**
 * Excludes UserDetailsServiceAutoConfiguration so Spring Boot does not
 * auto-generate a random password or a default login page.
 * Authentication is handled entirely by BearerTokenFilter.
 */
@SpringBootApplication(exclude = {UserDetailsServiceAutoConfiguration.class})
@OpenAPIDefinition(info = @Info(
    title       = "Error Code Manager API",
    version     = "3.0",
    description = "POST/PUT/DELETE endpoints require: Authorization: Bearer <token>"
))
public class ErrorCodeManagerApplication {

    public static void main(String[] args) {
        SpringApplication.run(ErrorCodeManagerApplication.class, args);
    }
}
