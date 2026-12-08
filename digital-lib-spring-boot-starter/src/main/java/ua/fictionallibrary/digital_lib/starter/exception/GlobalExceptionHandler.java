package ua.fictionallibrary.digital_lib.starter.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.net.URI;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(DataNotFoundException.class)
    public ProblemDetail handleDataNotFound(DataNotFoundException e) {
        log.warn("Data not found: {}", e.getMessage());
        return problem(HttpStatus.NOT_FOUND, "Data not found", "data-not-found", e.getMessage());
    }

    @ExceptionHandler(DuplicateException.class)
    public ProblemDetail handleDuplicate(DuplicateException e) {
        log.warn("Duplicate data: {}", e.getMessage());
        return problem(HttpStatus.CONFLICT, "Duplicate data", "duplicate-data", e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidationFail(MethodArgumentNotValidException e) {
        Map<String, String> errors = new HashMap<>();
        e.getBindingResult().getFieldErrors().forEach(error -> errors.put(error.getField(), error.getDefaultMessage()));
        log.warn("Failed to validate data: {}", errors);
        ProblemDetail problemDetail = problem(HttpStatus.BAD_REQUEST, "Failed to validate data", "validation-error",
                "Validation failed");
        problemDetail.setProperty("errors", errors);
        return problemDetail;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleMessageNotReadable(HttpMessageNotReadableException e) {
        log.warn("Failed to parse request body: {}", e.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Failed to parse request body", "malformed-request",
                "Malformed request body or unrecognized field");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        log.warn("Invalid value for parameter '{}': {}", e.getName(), e.getValue());
        return problem(HttpStatus.BAD_REQUEST, "Invalid parameter", "validation-error",
                "Invalid value for parameter '" + e.getName() + "'");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail handleMaxUploadSize(MaxUploadSizeExceededException e) {
        log.warn("Upload too large: {}", e.getMessage());
        return problem(HttpStatus.CONTENT_TOO_LARGE, "Upload too large", "business-rule-error",
                "Uploaded file is too large");
    }

    private static ProblemDetail problem(HttpStatus status, String title, String type, String detail) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(status, detail);
        problemDetail.setTitle(title);
        problemDetail.setType(URI.create("urn:problem-type:" + type));
        problemDetail.setProperty("timestamp", Instant.now());
        return problemDetail;
    }
}
