package ua.fictionallibrary.digital_lib.integration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import ua.fictionallibrary.digital_lib.coveranalysis.AnalysisStatus;
import ua.fictionallibrary.digital_lib.coveranalysis.CoverAnalysisService;
import ua.fictionallibrary.digital_lib.coveranalysis.dto.BookMetadataSuggestion;
import ua.fictionallibrary.digital_lib.coveranalysis.dto.CoverAnalysisResponse;
import ua.fictionallibrary.digital_lib.exception.InvalidUploadException;
import ua.fictionallibrary.digital_lib.user.UserRole;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
//TODO unite with CoverAnalysisIT into flow test after implementing its functional
class CoverAnalysisControllerIT extends AbstractIT {

    private static final String URL = "/api/v1/cover-analyses";
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt");

    @MockitoBean
    private CoverAnalysisService service;

    @BeforeEach
    void stubHistory() {
        when(service.findHistory(any(), any()))
                .thenAnswer(inv -> new PageImpl<CoverAnalysisResponse>(List.of(), inv.getArgument(1), 0));
    }

    @Test
    void analyze_byArchive_returnsServiceResponseForCurrentUser() throws Exception {
        String username = createUser(UserRole.DIGITAL_ARCHIVE_DEPARTMENT);
        UUID userId = userId(username);
        CoverAnalysisResponse response = response(AnalysisStatus.SUCCESS, new BookMetadataSuggestion(
                "Тигролови", List.of("Іван Багряний"), null, 1944, "Українська", "Книга", 0.9, "Чітке фото"), userId);
        when(service.analyze(any(), eq(userId))).thenReturn(response);

        analyzePng(bearerFor(username))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(response.id().toString()))
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.suggestion.name").value("Тигролови"))
                .andExpect(jsonPath("$.suggestion.authors[0]").value("Іван Багряний"))
                .andExpect(jsonPath("$.suggestion.publishingYear").value(1944))
                .andExpect(jsonPath("$.suggestion.confidence").value(0.9))
                .andExpect(jsonPath("$.createdBy").value(userId.toString()))
                .andExpect(jsonPath("$.createdByName").value("Doe John"));

        verify(service).analyze(any(), eq(userId));
    }

    @Test
    void analyze_fallback_returns200() throws Exception {
        when(service.analyze(any(), any()))
                .thenReturn(response(AnalysisStatus.FALLBACK, BookMetadataSuggestion.empty(), UUID.randomUUID()));

        analyzePng(asBookDeliveryDepartment())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FALLBACK"))
                .andExpect(jsonPath("$.suggestion.authors").isEmpty());
    }

    @Test
    void analyze_invalidUpload_returns422ProblemDetail() throws Exception {
        when(service.analyze(any(), any())).thenThrow(new InvalidUploadException("Підтримуються JPEG, PNG, WebP до 5 МБ"));

        analyzePng(asAdmin())
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    void analyze_byReader_returns403() throws Exception {
        analyzePng(asReader()).andExpect(status().isForbidden());
        verify(service, never()).analyze(any(), any());
    }

    @Test
    void analyze_anonymous_returns401() throws Exception {
        analyzePng(request -> request).andExpect(status().isUnauthorized());
        verify(service, never()).analyze(any(), any());
    }

    @Test
    void history_byReader_returns403() throws Exception {
        mockMvc.perform(get(URL).with(asReader())).andExpect(status().isForbidden());
    }

    @Test
    void history_anonymous_returns401() throws Exception {
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
    }

    @Test
    void history_passesStatusAndPageSortedNewestFirst() throws Exception {
        mockMvc.perform(get(URL).param("status", "FALLBACK").param("size", "1").with(asDigitalArchiveDepartment()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.page.totalElements").value(0));

        Pageable pageable = capturedPageable(AnalysisStatus.FALLBACK);
        assertThat(pageable.getPageSize()).isEqualTo(1);
        assertThat(pageable.getPageNumber()).isZero();
        assertThat(pageable.getSort()).isEqualTo(NEWEST_FIRST);
    }

    @Test
    void history_capsSizeAndIgnoresClientSort() throws Exception {
        mockMvc.perform(get(URL).param("size", "500").param("sort", "fileName,asc").with(asAdmin()))
                .andExpect(status().isOk());

        Pageable pageable = capturedPageable(null);
        assertThat(pageable.getPageSize()).isEqualTo(50);
        assertThat(pageable.getSort()).isEqualTo(NEWEST_FIRST);
    }

    private Pageable capturedPageable(AnalysisStatus expectedStatus) {
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(service).findHistory(eq(expectedStatus), captor.capture());
        return captor.getValue();
    }

    private ResultActions analyzePng(RequestPostProcessor auth) throws Exception {
        return mockMvc.perform(multipart(URL)
                .file(new MockMultipartFile("file", "cover.png", "image/png", TestFiles.coverPng()))
                .with(auth));
    }

    private static CoverAnalysisResponse response(AnalysisStatus status, BookMetadataSuggestion suggestion, UUID userId) {
        return new CoverAnalysisResponse(UUID.randomUUID(), "cover.png", "image/png", status, suggestion, 120,
                Instant.now(), userId, "Doe John");
    }
}
