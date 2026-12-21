package com.applyflow.billing_service.advices;

import com.applyflow.billing_service.exceptions.InactivePackageException;
import com.applyflow.billing_service.exceptions.InsufficientCreditsException;
import com.applyflow.billing_service.exceptions.InvalidPaymentSignatureException;
import com.applyflow.billing_service.exceptions.PaymentOrderNotFoundException;
import com.applyflow.billing_service.exceptions.ReservationNotFoundException;
import com.applyflow.billing_service.exceptions.WalletClosedException;
import com.applyflow.billing_service.exceptions.WalletNotFoundException;
import jakarta.persistence.OptimisticLockException;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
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

    @ExceptionHandler({
            WalletNotFoundException.class,
            PaymentOrderNotFoundException.class,
            ReservationNotFoundException.class
    })
    public ResponseEntity<APIResponse<?>> handleNotFound(RuntimeException ex) {
        APIError error = APIError.builder()
                .status(HttpStatus.NOT_FOUND)
                .message(ex.getMessage())
                .build();
        return buildErrorResponse(error);
    }

    @ExceptionHandler(InsufficientCreditsException.class)
    public ResponseEntity<APIResponse<?>> handleInsufficientCredits(InsufficientCreditsException ex) {
        APIError error = APIError.builder()
                .status(HttpStatus.PAYMENT_REQUIRED)
                .message(ex.getMessage())
                .subErrors(List.of(
                        "availableCredits: " + ex.getAvailableCredits(),
                        "requiredCredits: " + ex.getRequiredCredits()
                ))
                .build();
        return buildErrorResponse(error);
    }

    @ExceptionHandler(WalletClosedException.class)
    public ResponseEntity<APIResponse<?>> handleWalletClosed(WalletClosedException ex) {
        APIError error = APIError.builder()
                .status(HttpStatus.FORBIDDEN)
                .message(ex.getMessage())
                .build();
        return buildErrorResponse(error);
    }

    @ExceptionHandler(InactivePackageException.class)
    public ResponseEntity<APIResponse<?>> handleInactivePackage(InactivePackageException ex) {
        APIError error = APIError.builder()
                .status(HttpStatus.CONFLICT)
                .message(ex.getMessage())
                .build();
        return buildErrorResponse(error);
    }

    @ExceptionHandler(InvalidPaymentSignatureException.class)
    public ResponseEntity<APIResponse<?>> handleInvalidPaymentSignature(InvalidPaymentSignatureException ex) {
        log.warn("Invalid payment signature detected: {}", ex.getMessage());
        APIError error = APIError.builder()
                .status(HttpStatus.BAD_REQUEST)
                .message(ex.getMessage())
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
            ObjectOptimisticLockingFailureException.class,
            OptimisticLockException.class
    })
    public ResponseEntity<APIResponse<?>> handleOptimisticLock(Exception ex) {
        log.warn("Concurrent wallet modification conflict: {}", ex.getMessage());
        APIError error = APIError.builder()
                .status(HttpStatus.CONFLICT)
                .message("Concurrent update detected on the wallet. Please retry the request.")
                .build();
        return buildErrorResponse(error);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<APIResponse<?>> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        log.warn("Data integrity violation in billing-service: {}", ex.getMessage());
        APIError error = APIError.builder()
                .status(HttpStatus.CONFLICT)
                .message("Request conflicts with an existing record or database constraint.")
                .build();
        return buildErrorResponse(error);
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<APIResponse<?>> handleMissingHeader(MissingRequestHeaderException ex) {
        APIError error = APIError.builder()
                .status(HttpStatus.BAD_REQUEST)
                .message("Required header '" + ex.getHeaderName() + "' is missing.")
                .build();
        return buildErrorResponse(error);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<APIResponse<?>> handleUnreadableBody(HttpMessageNotReadableException ex) {
        log.warn("Malformed request body: {}", ex.getMessage());
        APIError error = APIError.builder()
                .status(HttpStatus.BAD_REQUEST)
                .message("Malformed JSON request body or invalid field value.")
                .build();
        return buildErrorResponse(error);
    }

    @ExceptionHandler({
            MissingServletRequestParameterException.class,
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

    @ExceptionHandler(Exception.class)
    public ResponseEntity<APIResponse<?>> handleGenericException(Exception ex) {
        log.error("Unhandled exception in billing-service: {}", ex.getMessage(), ex);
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