package ua.fictionallibrary.digital_lib.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import ua.fictionallibrary.digital_lib.exception.ApplicationExceptionHandler;

import static org.assertj.core.api.Assertions.assertThat;

class ApplicationExceptionHandlerTest {

    private final ApplicationExceptionHandler handler = new ApplicationExceptionHandler();

    @Test
    void maxUploadSize_returns413ProblemDetail() {
        ProblemDetail problem = handler.handleMaxUploadSize(new MaxUploadSizeExceededException(10));

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.CONTENT_TOO_LARGE.value());
        assertThat(problem.getTitle()).isEqualTo("Upload too large");
        assertThat(problem.getDetail()).isEqualTo("Uploaded file is too large");
        assertThat(problem.getType().toString()).isEqualTo("urn:problem-type:business-rule-error");
        assertThat(problem.getProperties()).containsKey("timestamp");
    }
}
