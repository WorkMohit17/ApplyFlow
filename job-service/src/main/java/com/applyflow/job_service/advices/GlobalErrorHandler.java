package com.applyflow.job_service.advices;

import com.applyflow.job_service.exceptions.DuplicateApplicationException;
import com.applyflow.job_service.exceptions.QuotaExceededException;
import com.applyflow.job_service.exceptions.ResourceNotFoundException;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;

@Slf4j
@RestControllerAdvice
public class GlobalErrorHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<APIResponse<?>> handleResourceNotFound(ResourceNotFoundException ex) {
        APIError error = APIError.builder()
                .status(HttpStatus.NOT_FOUND)
                .message(ex.getMessage())
                .build();
        return buildErrorResponse(error);
    }

    @ExceptionHandler(DuplicateApplicationException.class)
    public ResponseEntity<APIResponse<?>> handleDuplicateApplication(DuplicateApplicationException ex) {
        APIError error = APIError.builder()
                .status(HttpStatus.CONFLICT)
                .message(ex.getMessage())
                .build();
        return buildErrorResponse(error);
    }

    @ExceptionHandler(QuotaExceededException.class)
    public ResponseEntity<APIResponse<?>> handleQuotaExceeded(QuotaExceededException ex) {
        APIError error = APIError.builder()
                .status(HttpStatus.PAYMENT_REQUIRED)
                .message(ex.getMessage())
                .build();
        return buildErrorResponse(error);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<APIResponse<?>> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        log.warn("Database constraint violation in job-service: {}", ex.getMostSpecificCause().getMessage());
        APIError error = APIError.builder()
                .status(HttpStatus.CONFLICT)
                .message("Request conflicts with existing job or application data.")
                .build();
        return buildErrorResponse(error);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<APIResponse<?>> handleValidationErrors(MethodArgumentNotValidException ex) {
        List<String> subErrors = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(fieldError -> fieldError.getField() + ": " + fieldError.getDefaultMessage())
                .toList();

        APIError error = APIError.builder()
                .status(HttpStatus.BAD_REQUEST)
                .message("Input validation failed")
                .subErrors(subErrors)
                .build();
        return buildErrorResponse(error);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<APIResponse<?>> handleConstraintViolation(ConstraintViolationException ex) {
        List<String> subErrors = ex.getConstraintViolations()
                .stream()
                .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
                .toList();

        APIError error = APIError.builder()
                .status(HttpStatus.BAD_REQUEST)
                .message("Constraint validation failed")
                .subErrors(subErrors)
                .build();
        return buildErrorResponse(error);
    }

    @ExceptionHandler({
            MissingRequestHeaderException.class,
            MissingServletRequestParameterException.class,
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            IllegalArgumentException.class
    })
    public ResponseEntity<APIResponse<?>> handleMalformedRequest(Exception ex) {
        APIError error = APIError.builder()
                .status(HttpStatus.BAD_REQUEST)
                .message(ex.getMessage())
                .build();
        return buildErrorResponse(error);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<APIResponse<?>> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        APIError error = APIError.builder()
                .status(HttpStatus.METHOD_NOT_ALLOWED)
                .message(ex.getMessage())
                .build();
        return buildErrorResponse(error);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<APIResponse<?>> handleGenericException(Exception ex) {
        log.error("Unhandled exception in job-service: {}", ex.getMessage(), ex);
        APIError error = APIError.builder()
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .message("An unexpected internal server error occurred.")
                .build();
        return buildErrorResponse(error);
    }

    private ResponseEntity<APIResponse<?>> buildErrorResponse(APIError error) {
        return new ResponseEntity<>(new APIResponse<>(error), error.getStatus());
    }
}