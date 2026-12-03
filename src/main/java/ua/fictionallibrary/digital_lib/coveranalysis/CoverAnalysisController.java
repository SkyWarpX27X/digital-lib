package ua.fictionallibrary.digital_lib.coveranalysis;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import ua.fictionallibrary.digital_lib.coveranalysis.dto.CoverAnalysisResponse;
import ua.fictionallibrary.digital_lib.security.AppUserDetails;

@RestController
@RequestMapping("/api/v1/cover-analyses")
@Tag(name = "Аналіз обкладинок", description = "AI-розпізнавання метаданих книги з фото обкладинки та історія аналізів")
@SecurityRequirement(name = "bearerAuth")
public class CoverAnalysisController {
    private static final int MAX_PAGE_SIZE = 50;

    private final CoverAnalysisService service;

    public CoverAnalysisController(CoverAnalysisService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Розпізнати метадані книги з фото обкладинки",
            description = "Повертає пропозицію для форми додавання книги; книгу не створює. Якщо розпізнати не вдалося " +
                    "(помилка або ліміт моделі), відповідь теж 200 зі статусом FALLBACK і порожньою пропозицією")
    @ApiResponse(responseCode = "200", description = "Аналіз виконано (SUCCESS або FALLBACK)")
    @ApiResponse(responseCode = "422", description = "Файл порожній, не JPEG/PNG/WebP або більший за 5 МБ", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "Потрібно увійти", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Доступно лише працівникам", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<CoverAnalysisResponse> analyze(@RequestPart("file") MultipartFile file,
                                                         @AuthenticationPrincipal AppUserDetails user) {
        return ResponseEntity.ok(service.analyze(file, user.getId()));
    }

    @GetMapping
    @Operation(summary = "Отримати історію аналізів обкладинок",
            description = "Від найновіших до найстаріших. Розмір сторінки — не більше 50")
    @ApiResponse(responseCode = "200", description = "Сторінку історії успішно отримано")
    @ApiResponse(responseCode = "401", description = "Потрібно увійти", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Доступно лише працівникам", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<PagedModel<CoverAnalysisResponse>> getHistory(
            @Parameter(description = "Статус аналізу; без нього — усі") @RequestParam(required = false) AnalysisStatus status,
            @Parameter(description = "Номер сторінки, з 0") @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Розмір сторінки, 1–50") @RequestParam(defaultValue = "20") int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return ResponseEntity.ok(new PagedModel<>(service.findHistory(status, pageable)));
    }
}
