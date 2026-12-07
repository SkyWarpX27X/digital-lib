package ua.fictionallibrary.digital_lib.physicalbook;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedModel;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import ua.fictionallibrary.digital_lib.common.BookFilter;
import ua.fictionallibrary.digital_lib.common.BookFilterOptions;
import ua.fictionallibrary.digital_lib.common.JobStarted;
import ua.fictionallibrary.digital_lib.common.OnCreate;
import ua.fictionallibrary.digital_lib.common.OnUpdate;
import ua.fictionallibrary.digital_lib.security.AppUserDetails;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import ua.fictionallibrary.digital_lib.physicalbook.dto.ImportErrorResponse;
import ua.fictionallibrary.digital_lib.physicalbook.dto.ImportStatusResponse;
import ua.fictionallibrary.digital_lib.physicalbook.dto.PhysicalBookRequest;
import ua.fictionallibrary.digital_lib.physicalbook.dto.PhysicalBookResponse;

import java.net.URI;
import java.util.*;

@RestController
@RequestMapping("/api/v1/physical-books")
@Tag(name = "Фізичні книги", description = "Керування створенням, редагуванням, видаленням та отриманням фізичних книг")
@SecurityRequirement(name = "bearerAuth")
public class PhysicalBookController {
    private final PhysicalBookService service;
    private final PhysicalBookImportService importService;

    public PhysicalBookController(PhysicalBookService service, PhysicalBookImportService importService) {
        this.service = service;
        this.importService = importService;
    }

    @GetMapping("/{id}")
    @Operation(summary = "Отримати фізичну книгу за ID", description = "Повертає повні дані фізичної книги")
    @ApiResponse(responseCode = "200", description = "Фізичну книгу знайдено")
    @ApiResponse(responseCode = "404", description = "Фізичну книгу з вказаним ID не знайдено", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<PhysicalBookResponse> getBookById(@PathVariable UUID id) {
        PhysicalBookResponse book = service.getPhysicalBook(id);
        return ResponseEntity.ok(book);
    }

    @GetMapping("/filter-options")
    @Operation(summary = "Отримати значення для фільтрів каталогу",
            description = "Унікальні теми, мови та види ресурсів, наявні серед фізичних книг, за абеткою")
    @ApiResponse(responseCode = "200", description = "Значення фільтрів успішно отримано")
    public ResponseEntity<BookFilterOptions> getFilterOptions() {
        return ResponseEntity.ok(service.getFilterOptions());
    }

    @GetMapping
    @Operation(summary = "Отримати список фізичних книг")
    @ApiResponse(responseCode = "200", description = "Сторінку книг успішно отримано")
    @ApiResponse(responseCode = "400", description = "Сортування за непідтримуваним полем", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<PagedModel<PhysicalBookResponse>> getBooks(@ParameterObject BookFilter filter, @ParameterObject Pageable pageable) {
        return ResponseEntity.ok(new PagedModel<>(service.getAllPhysicalBooks(filter, pageable)));
    }

    @PostMapping
    @Operation(summary = "Створити нову фізичну книгу")
    @ApiResponse(responseCode = "201", description = "Книгу успішно створено")
    @ApiResponse(responseCode = "400", description = "Некоректні вхідні дані запиту", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<PhysicalBookResponse> createBook(@Validated(OnCreate.class) @RequestBody PhysicalBookRequest request) {
        PhysicalBookResponse response = service.addPhysicalBook(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(response.id()).toUri();
        return ResponseEntity.created(location).body(response);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Оновити дані фізичної книги")
    @ApiResponse(responseCode = "200", description = "Книгу успішно оновлено")
    @ApiResponse(responseCode = "400", description = "Некоректні вхідні дані запиту", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Фізичну книгу не знайдено", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<PhysicalBookResponse> updateBook(@PathVariable UUID id, @Validated(OnUpdate.class) @RequestBody PhysicalBookRequest request) {
        PhysicalBookResponse response = service.updatePhysicalBook(id, request);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Видалити фізичну книгу за ID")
    @ApiResponse(responseCode = "204", description = "Фізичну книгу успішно видалено")
    @ApiResponse(responseCode = "404", description = "Фізичну книгу не знайдено", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<PhysicalBookResponse> deleteBook(@PathVariable UUID id) {
        service.deletePhysicalBook(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Запустити імпорт фізичних книг з CSV")
    @ApiResponse(responseCode = "202", description = "Імпорт запущено")
    @ApiResponse(responseCode = "422", description = "Файл порожній, не .csv або завеликий", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<JobStarted> startImport(@RequestPart("file") MultipartFile file,
                                                  @AuthenticationPrincipal AppUserDetails user) {
        return ResponseEntity.accepted().body(importService.startImport(file, user.getId()));
    }

    @GetMapping("/import/{executionId}")
    @Operation(summary = "Отримати стан імпорту")
    @ApiResponse(responseCode = "200", description = "Стан імпорту")
    @ApiResponse(responseCode = "404", description = "Імпорт не знайдено", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<ImportStatusResponse> getImportStatus(@PathVariable long executionId) {
        return ResponseEntity.ok(importService.getStatus(executionId));
    }

    @GetMapping("/import/{executionId}/errors")
    @Operation(summary = "Отримати пропущені рядки імпорту")
    @ApiResponse(responseCode = "200", description = "Сторінку помилок отримано")
    @ApiResponse(responseCode = "404", description = "Імпорт не знайдено", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<PagedModel<ImportErrorResponse>> getImportErrors(@PathVariable long executionId,
                                                                          @ParameterObject Pageable pageable) {
        return ResponseEntity.ok(new PagedModel<>(importService.getErrors(executionId, pageable)));
    }
}
