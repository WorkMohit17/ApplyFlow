package com.applyflow.profile_service.advices;

import com.applyflow.profile_service.exceptions.BadRequestException;
import com.applyflow.profile_service.exceptions.DuplicateResumeException;
import com.applyflow.profile_service.exceptions.FileStorageException;
import com.applyflow.profile_service.exceptions.InvalidFileException;
import com.applyflow.profile_service.exceptions.QuotaExceededException;
import com.applyflow.profile_service.exceptions.ResourceNotFoundException;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.util.List;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<APIResponse<?>> handleResourceNotFound(ResourceNotFoundException ex) {
        APIError error = APIError.builder()
                .status(HttpStatus.NOT_FOUND)
                .message(ex.getMessage())
                .build();
        return buildErrorResponse(error);
    }

    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<APIResponse<?>> handleBadRequest(BadRequestException ex) {
        APIError error = APIError.builder()
                .status(HttpStatus.BAD_REQUEST)
                .message(ex.getMessage())
                .build();
        return buildErrorResponse(error);
    }

    @ExceptionHandler(InvalidFileException.class)
    public ResponseEntity<APIResponse<?>> handleInvalidFile(InvalidFileException ex) {
        APIError error = APIError.builder()
                .status(HttpStatus.BAD_REQUEST)
                .message(ex.getMessage())
                .build();
        return buildErrorResponse(error);
    }

    @ExceptionHandler(DuplicateResumeException.class)
    public ResponseEntity<APIResponse<?>> handleDuplicateResume(DuplicateResumeException ex) {
        List<String> details = ex.getExistingResumeId() != null
                ? List.of("existingResumeId: " + ex.getExistingResumeId())
                : null;

        APIError error = APIError.builder()
                .status(HttpStatus.CONFLICT)
                .message(ex.getMessage())
                .subErrors(details)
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

    @ExceptionHandler(FileStorageException.class)
    public ResponseEntity<APIResponse<?>> handleFileStorage(FileStorageException ex) {
        log.error("Object storage failure: {}", ex.getMessage(), ex);
        APIError error = APIError.builder()
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .message("Failed to process resume file in object storage.")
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

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<APIResponse<?>> handleMaxUploadSizeExceeded(MaxUploadSizeExceededException ex) {
        APIError error = APIError.builder()
                .status(HttpStatus.valueOf(413))
                .message("Uploaded file exceeds the maximum allowed size limit.")
                .build();
        return buildErrorResponse(error);
    }

    @ExceptionHandler({
            MissingServletRequestPartException.class,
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

    @ExceptionHandler(Exception.class)
    public ResponseEntity<APIResponse<?>> handleGenericException(Exception ex) {
        log.error("Unhandled exception in profile-service: {}", ex.getMessage(), ex);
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