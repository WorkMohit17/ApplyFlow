package com.applyflow.identity_service.advices;

import com.applyflow.identity_service.exceptions.*;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.UnsupportedJwtException;
import io.jsonwebtoken.security.SignatureException;
import jakarta.persistence.EntityExistsException;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.ServletException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.io.IOException;
import java.util.List;
import java.util.NoSuchElementException;

@RestControllerAdvice
public class GlobalErrorHandler {

    // --- 400 Bad Request ---

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<APIResponse<?>> handleValidationErrors(MethodArgumentNotValidException ex) {
        List<String> errors = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .toList();

        APIError apiError = APIError.builder()
                .status(HttpStatus.BAD_REQUEST)
                .message("Input validation failed.")
                .subErrors(errors)
                .build();

        return buildErrorResponseEntity(apiError);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<APIResponse<?>> handleConstraintViolation(ConstraintViolationException ex) {
        List<String> errors = ex.getConstraintViolations()
                .stream()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .toList();

        APIError apiError = APIError.builder()
                .status(HttpStatus.BAD_REQUEST)
                .message("Constraint violation.")
                .subErrors(errors)
                .build();

        return buildErrorResponseEntity(apiError);
    }

    @ExceptionHandler({
            BadRequestException.class,
            IllegalArgumentException.class,
            HttpMessageNotReadableException.class
    })
    public ResponseEntity<APIResponse<?>> handleBadRequest(RuntimeException ex) {
        APIError apiError = APIError.builder()
                .status(HttpStatus.BAD_REQUEST)
                .message(ex.getMessage())
                .build();

        return buildErrorResponseEntity(apiError);
    }

    // --- 401 Unauthorized (Auth & JWT Exceptions) ---

    @ExceptionHandler({
            BadCredentialsException.class,
            AuthenticationException.class,
            InvalidTokenException.class
    })
    public ResponseEntity<APIResponse<?>> handleAuthenticationException(RuntimeException ex) {
        APIError apiError = APIError.builder()
                .status(HttpStatus.UNAUTHORIZED)
                .message(ex.getMessage())
                .build();

        return buildErrorResponseEntity(apiError);
    }

    @ExceptionHandler(ExpiredJwtException.class)
    public ResponseEntity<APIResponse<?>> handleExpiredJwtException(ExpiredJwtException ex) {
        APIError apiError = APIError.builder()
                .status(HttpStatus.UNAUTHORIZED)
                .message("JWT token has expired.")
                .build();

        return buildErrorResponseEntity(apiError);
    }

    @ExceptionHandler(SignatureException.class)
    public ResponseEntity<APIResponse<?>> handleSignatureException(SignatureException ex) {
        APIError apiError = APIError.builder()
                .status(HttpStatus.UNAUTHORIZED)
                .message("Invalid JWT signature.")
                .build();

        return buildErrorResponseEntity(apiError);
    }

    @ExceptionHandler({MalformedJwtException.class, UnsupportedJwtException.class})
    public ResponseEntity<APIResponse<?>> handleMalformedJwtException(JwtException ex) {
        APIError apiError = APIError.builder()
                .status(HttpStatus.UNAUTHORIZED)
                .message("Malformed or unsupported JWT token.")
                .build();

        return buildErrorResponseEntity(apiError);
    }

    @ExceptionHandler(JwtException.class)
    public ResponseEntity<APIResponse<?>> handleGenericJwtException(JwtException ex) {
        APIError apiError = APIError.builder()
                .status(HttpStatus.UNAUTHORIZED)
                .message("Invalid JWT token.")
                .build();

        return buildErrorResponseEntity(apiError);
    }

    // --- 403 Forbidden ---

    @ExceptionHandler({
            DisabledException.class,
            LockedException.class,
            AccountInactiveException.class,
            AccessDeniedException.class
    })
    public ResponseEntity<APIResponse<?>> handleForbiddenException(RuntimeException ex) {
        APIError apiError = APIError.builder()
                .status(HttpStatus.FORBIDDEN)
                .message(ex.getMessage())
                .build();

        return buildErrorResponseEntity(apiError);
    }

    // --- 404 Not Found ---

    @ExceptionHandler({
            ResourceNotFoundException.class,
            EntityNotFoundException.class,
            NoSuchElementException.class
    })
    public ResponseEntity<APIResponse<?>> handleResourceNotFound(RuntimeException ex) {
        APIError apiError = APIError.builder()
                .status(HttpStatus.NOT_FOUND)
                .message(ex.getMessage())
                .build();

        return buildErrorResponseEntity(apiError);
    }

    // --- 409 Conflict ---

    @ExceptionHandler({
            ResourceAlreadyExistsException.class,
            EntityExistsException.class
    })
    public ResponseEntity<APIResponse<?>> handleConflictException(RuntimeException ex) {
        APIError apiError = APIError.builder()
                .status(HttpStatus.CONFLICT)
                .message(ex.getMessage())
                .build();

        return buildErrorResponseEntity(apiError);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<APIResponse<?>> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        APIError apiError = APIError.builder()
                .status(HttpStatus.CONFLICT)
                .message("Database constraint violation: duplicate or invalid data.")
                .build();

        return buildErrorResponseEntity(apiError);
    }


    // --- 500 Internal Server Error (Servlet, IO & Unhandled Exceptions) ---

    @ExceptionHandler({ServletException.class, IOException.class})
    public ResponseEntity<APIResponse<?>> handleServletAndIoExceptions(Exception ex) {
        APIError apiError = APIError.builder()
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .message("Request processing failed due to a server I/O or servlet error.")
                .build();

        return buildErrorResponseEntity(apiError);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<APIResponse<?>> handleInternalServerError(Exception ex) {
        APIError apiError = APIError.builder()
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .message("An unexpected internal server error occurred.")
                .build();

        return buildErrorResponseEntity(apiError);
    }

    private ResponseEntity<APIResponse<?>> buildErrorResponseEntity(APIError apiError) {
        return new ResponseEntity<>(new APIResponse<>(apiError), apiError.getStatus());
    }
}