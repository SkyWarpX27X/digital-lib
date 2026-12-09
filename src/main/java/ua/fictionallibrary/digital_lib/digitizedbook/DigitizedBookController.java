package ua.fictionallibrary.digital_lib.digitizedbook;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.core.io.InputStreamResource;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import ua.fictionallibrary.digital_lib.common.BookFilter;
import ua.fictionallibrary.digital_lib.common.BookFilterOptions;
import ua.fictionallibrary.digital_lib.common.JobStarted;
import ua.fictionallibrary.digital_lib.common.OnCreate;
import ua.fictionallibrary.digital_lib.common.OnUpdate;
import ua.fictionallibrary.digital_lib.digitizedbook.dto.DigitizedBookRequest;
import ua.fictionallibrary.digital_lib.digitizedbook.dto.DigitizedBookResponse;
import ua.fictionallibrary.digital_lib.digitizedbook.dto.ExportStatusResponse;

import ua.fictionallibrary.digital_lib.digitizedbook.dto.StoredFile;
import ua.fictionallibrary.digital_lib.security.AppUserDetails;
import ua.fictionallibrary.digital_lib.security.Viewer;

import java.net.URI;
import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/digitized-books")
@Tag(name = "Оцифровані книги", description = "Керування створенням, редагуванням, видаленням та отриманням оцифрованих книг")
public class DigitizedBookController {
    private final DigitizedBookService service;
    private final DigitizedBookExportService exportService;

    public DigitizedBookController(DigitizedBookService service, DigitizedBookExportService exportService) {
        this.service = service;
        this.exportService = exportService;
    }

    @PostMapping("/export")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Запустити експорт каталогу оцифрованих книг у CSV",
            description = "Лише метадані й посилання на сторінку книги.")
    @ApiResponse(responseCode = "202", description = "Експорт запущено")
    public ResponseEntity<JobStarted> startExport(@AuthenticationPrincipal AppUserDetails user) {
        return ResponseEntity.accepted().body(exportService.startExport(user.getId()));
    }

    @GetMapping("/export/{executionId}")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Отримати стан експорту")
    @ApiResponse(responseCode = "200", description = "Стан експорту")
    @ApiResponse(responseCode = "404", description = "Експорт не знайдено", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<ExportStatusResponse> getExportStatus(@PathVariable long executionId) {
        return ResponseEntity.ok(exportService.getStatus(executionId));
    }

    @GetMapping("/export/{executionId}/file")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Завантажити CSV експорту")
    @ApiResponse(responseCode = "200", description = "CSV-файл каталогу", content = @Content(mediaType = "text/csv"))
    @ApiResponse(responseCode = "404", description = "Експорт не знайдено", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Експорт ще не завершено", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<InputStreamResource> getExportFile(@PathVariable long executionId) {
        StoredFile file = exportService.getFile(executionId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("digitized-books-" + LocalDate.now() + ".csv").build().toString())
                .body(new InputStreamResource(file.data()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Отримати оцифровану книгу за ID", description = "Повертає метадані книги. Посилання на PDF (pdfUrl) є лише тоді, " +
            "коли користувач може читати книгу (canRead): книга вільного доступу, або користувач — працівник чи читач із читацьким квитком")
    @ApiResponse(responseCode = "200", description = "Оцифровану книгу знайдено")
    @ApiResponse(responseCode = "404", description = "Оцифровану книгу з вказаним ID не знайдено", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<DigitizedBookResponse> getBookById(@PathVariable UUID id, @AuthenticationPrincipal AppUserDetails user) {
        return ResponseEntity.ok(service.getDigitizedBook(id, Viewer.of(user)));
    }

    @GetMapping("/{id}/pdf")
    @Operation(summary = "Отримати PDF-файл оцифрованої книги", description = "Віддає PDF для перегляду в браузері")
    @ApiResponse(responseCode = "200", description = "PDF-файл книги", content = @Content(mediaType = MediaType.APPLICATION_PDF_VALUE))
    @ApiResponse(responseCode = "401", description = "Книга під авторським правом: потрібно увійти", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Книга під авторським правом доступна лише читачам із читацьким квитком і працівникам", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Оцифровану книгу з вказаним ID не знайдено", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<InputStreamResource> getPdf(@PathVariable UUID id, @AuthenticationPrincipal AppUserDetails user) {
        return inline(service.getPdf(id, Viewer.of(user)));
    }

    @GetMapping("/{id}/cover")
    @Operation(summary = "Отримати обкладинку оцифрованої книги", description = "Віддає зображення обкладинки (JPEG або PNG)")
    @ApiResponse(responseCode = "200", description = "Зображення обкладинки", content = @Content(mediaType = "image/*"))
    @ApiResponse(responseCode = "404", description = "Книгу не знайдено або в неї немає обкладинки", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<InputStreamResource> getCover(@PathVariable UUID id) {
        return inline(service.getCover(id));
    }

    private static ResponseEntity<InputStreamResource> inline(StoredFile file) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().build().toString())
                .body(new InputStreamResource(file.data()));
    }

    @GetMapping("/filter-options")
    @Operation(summary = "Отримати значення для фільтрів каталогу",
            description = "Унікальні теми, мови та види ресурсів, наявні серед оцифрованих книг, за абеткою")
    @ApiResponse(responseCode = "200", description = "Значення фільтрів успішно отримано")
    public ResponseEntity<BookFilterOptions> getFilterOptions() {
        return ResponseEntity.ok(service.getFilterOptions());
    }

    @GetMapping
    @Operation(summary = "Отримати список оцифрованих книг")
    @ApiResponse(responseCode = "200", description = "Сторінку книг успішно отримано")
    @ApiResponse(responseCode = "400", description = "Сортування за непідтримуваним полем", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<PagedModel<DigitizedBookResponse>> getBooks(@ParameterObject BookFilter filter,
                                                                      @ParameterObject Pageable pageable,
                                                                      @AuthenticationPrincipal AppUserDetails user) {
        return ResponseEntity.ok(new PagedModel<>(service.getAllDigitizedBooks(filter, pageable, Viewer.of(user))));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Створити нову оцифровану книгу", description = "Реєструє нову оцифровану книгу на основі існуючої фізичної книги")
    @ApiResponse(responseCode = "201", description = "Книгу успішно створено")
    @ApiResponse(responseCode = "400", description = "Некоректні вхідні дані запиту", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<DigitizedBookResponse> createBook(
            @RequestPart("data") @Validated(OnCreate.class) DigitizedBookRequest data,
            @RequestPart("pdf") MultipartFile pdf,
            @RequestPart(value = "cover", required = false) MultipartFile cover) {
        DigitizedBookResponse response = service.addDigitizedBook (data, data.physicalBookId(), pdf, cover);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(response.id()).toUri();
        return ResponseEntity.created(location).body(response);
    }


    @PutMapping("/{id}")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Оновити дані оцифрованої книги")
    @ApiResponse(responseCode = "200", description = "Книгу успішно оновлено")
    @ApiResponse(responseCode = "400", description = "Некоректні вхідні дані запиту", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Оцифровану книгу не знайдено", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<DigitizedBookResponse> updateBook(@PathVariable UUID id, @Validated(OnUpdate.class)
    @RequestBody DigitizedBookRequest request) {
        DigitizedBookResponse response = service.updateDigitizedBook(id, request);
        return ResponseEntity.ok(response);
    }

    @PutMapping(value = "/{id}/cover", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Замінити обкладинку оцифрованої книги",
            description = "Завантажує нову обкладинку (JPEG, PNG або WebP); зображення іншої пропорції обрізається по центру до 2:3. Попередня обкладинка видаляється")
    @ApiResponse(responseCode = "200", description = "Обкладинку успішно замінено")
    @ApiResponse(responseCode = "404", description = "Оцифровану книгу не знайдено", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "413", description = "Файл завеликий", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422", description = "Файл не є коректною обкладинкою", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<DigitizedBookResponse> updateCover(@PathVariable UUID id, @RequestPart("cover") MultipartFile cover) {
        return ResponseEntity.ok(service.updateCover(id, cover));
    }

    @DeleteMapping("/{id}")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Видалити оцифровану книгу за ID")
    @ApiResponse(responseCode = "204", description = "Оцифровану книгу успішно видалено")
    @ApiResponse(responseCode = "404", description = "Оцифровану книгу не знайдено", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<DigitizedBookResponse> deleteBook(@PathVariable UUID id) {
        service.deleteDigitizedBook(id);
        return ResponseEntity.noContent().build();
    }
}
