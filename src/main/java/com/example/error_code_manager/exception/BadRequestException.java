package com.example.error_code_manager.exception;

/**
 * Thrown when a caller supplies invalid input (malformed query, unknown field
 * name, invalid regex syntax, etc.).  Mapped to HTTP 400 by
 * {@link GlobalExceptionHandler}, keeping it distinct from business-logic
 * conflicts ({@link IllegalArgumentException} → 409).
 */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
