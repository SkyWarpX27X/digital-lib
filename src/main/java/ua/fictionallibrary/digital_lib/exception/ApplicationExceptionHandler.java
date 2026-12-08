package ua.fictionallibrary.digital_lib.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.time.Instant;

@Order(1)
@RestControllerAdvice
public class ApplicationExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApplicationExceptionHandler.class);

    @ExceptionHandler(LibraryCardNotFoundException.class)
    public ProblemDetail handleLibraryCardNotFound(LibraryCardNotFoundException e) {
        log.warn("Library card required: {}", e.getMessage());
        return businessRule(HttpStatus.UNPROCESSABLE_CONTENT, "Library card not exists", e);
    }

    @ExceptionHandler(InvalidOrderUpdateException.class)
    public ProblemDetail handleInvalidOrder(InvalidOrderUpdateException e) {
        log.warn("Invalid order status: {}", e.getMessage());
        return businessRule(HttpStatus.UNPROCESSABLE_CONTENT, "Invalid order status", e);
    }

    @ExceptionHandler(SelfDeactivationException.class)
    public ProblemDetail handleSelfDeactivation(SelfDeactivationException e) {
        log.warn("Self deactivation attempt: {}", e.getMessage());
        return businessRule(HttpStatus.UNPROCESSABLE_CONTENT, "Self deactivation is not allowed", e);
    }

    @ExceptionHandler(IllegalResourceTypeException.class)
    public ProblemDetail handleIllegalResourceType(IllegalResourceTypeException e) {
        log.warn("Failed to validate resource type: {}", e.getMessage());
        return businessRule(HttpStatus.UNPROCESSABLE_CONTENT, "Failed to validate resource type", e);
    }

    @ExceptionHandler(InvalidUploadException.class)
    public ProblemDetail handleInvalidUpload(InvalidUploadException e) {
        log.warn("Invalid upload: {}", e.getMessage());
        return businessRule(HttpStatus.UNPROCESSABLE_CONTENT, "Invalid upload", e);
    }

    @ExceptionHandler(JobNotCompletedException.class)
    public ProblemDetail handleJobNotCompleted(JobNotCompletedException e) {
        log.warn("Job not completed: {}", e.getMessage());
        return businessRule(HttpStatus.CONFLICT, "Job not completed", e);
    }

    @ExceptionHandler(InvalidSortException.class)
    public ProblemDetail handleInvalidSort(InvalidSortException e) {
        log.warn("Invalid sort: {}", e.getMessage());
        ProblemDetail problemDetail = businessRule(HttpStatus.BAD_REQUEST, "Invalid sort", e);
        problemDetail.setType(URI.create("urn:problem-type:validation-error"));
        return problemDetail;
    }

    private static ProblemDetail businessRule(HttpStatus status, String title, Exception e) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(status, e.getMessage());
        problemDetail.setTitle(title);
        problemDetail.setType(URI.create("urn:problem-type:business-rule-error"));
        problemDetail.setProperty("timestamp", Instant.now());
        return problemDetail;
    }
}
