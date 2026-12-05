package ua.fictionallibrary.digital_lib.bookorder;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedModel;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import ua.fictionallibrary.digital_lib.security.AppUserDetails;
import ua.fictionallibrary.digital_lib.security.Viewer;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import ua.fictionallibrary.digital_lib.common.OnCreate;
import ua.fictionallibrary.digital_lib.bookorder.dto.BookOrderRequest;
import ua.fictionallibrary.digital_lib.bookorder.dto.BookOrderResponse;

import java.net.URI;
import java.util.*;

@RestController
@RequestMapping("/api/v1/book-orders")
@Tag(name = "Замовлення книги на оцифрування", description = "Керування створенням, редагуванням та отриманням замовлень (видалення не підтримується)")
@SecurityRequirement(name = "bearerAuth")
public class BookOrderController {
    private final BookOrderService service;

    public BookOrderController(BookOrderService service){
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "Створити нове замовлення", description = "Створити замовлення на основі картки читача та фізичної книги")
    @ApiResponse(responseCode = "201", description = "Замовлення успішно створено")
    @ApiResponse(responseCode = "400", description = "Некоректні вхідні дані запиту", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Фізичну книгу не знайдено", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Замовлення на книгу вже було створено", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422", description = "У користувача відсутня картка читача", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<BookOrderResponse> createBookOrder(@Validated(OnCreate.class) @RequestBody BookOrderRequest request,
                                                             @AuthenticationPrincipal AppUserDetails user){
        BookOrderResponse response = service.addBookOrder(request, user.getId());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(response.id()).toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping
    @Operation(summary = "Отримати сторінку замовлень", description = "onlyOpen — лише відкриті (за замовчуванням так); "
            + "q — частина назви книги, авторів або імені замовника.")
    @ApiResponse(responseCode = "200", description = "Сторінку замовлень успішно отримано")
    @ApiResponse(responseCode = "400", description = "Сортування за непідтримуваним полем", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<PagedModel<BookOrderResponse>> getBookOrders(@RequestParam(defaultValue = "true") boolean onlyOpen,
                                                                       @RequestParam(required = false) String q,
                                                                       @ParameterObject Pageable pageable) {
        return ResponseEntity.ok(new PagedModel<>(service.getBookOrders(onlyOpen, q, pageable)));
    }

    @GetMapping("/my")
    @Operation(summary = "Отримати замовлення поточного читача", description = "Усі замовлення автора запиту, відкриті й закриті")
    @ApiResponse(responseCode = "200", description = "Список замовлень успішно отримано")
    public ResponseEntity<List<BookOrderResponse>> getMyBookOrders(@AuthenticationPrincipal AppUserDetails user){
        return ResponseEntity.ok(service.getUserBookOrders(user.getId()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Отримати замовлення за ID")
    @ApiResponse(responseCode = "200", description = "Замовлення знайдено")
    @ApiResponse(responseCode = "403", description = "Читач може переглядати лише власні замовлення", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Замовлення з вказаним ID не знайдено", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<BookOrderResponse> getBookOrder(@PathVariable UUID id, @AuthenticationPrincipal AppUserDetails user){
        return ResponseEntity.ok(service.getBookOrder(id, Viewer.of(user)));
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Оновити статус замовлення за ID", description = "Оновлення статусу з відкритого на закрите (протилежне видає помилку)")
    @ApiResponse(responseCode = "200", description = "Статус замовлення оновлено")
    @ApiResponse(responseCode = "403", description = "Читач може змінювати лише власні замовлення", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Замовлення з вказаним ID не знайдено", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422", description = "Нелегальний перехід статусу замовлення", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<BookOrderResponse> updateOrderStatus(@PathVariable UUID id, @RequestBody UpdateStatusCommand command,
                                                               @AuthenticationPrincipal AppUserDetails user){
        return ResponseEntity.ok(service.updateStatus(id, command, Viewer.of(user)));
    }
}
