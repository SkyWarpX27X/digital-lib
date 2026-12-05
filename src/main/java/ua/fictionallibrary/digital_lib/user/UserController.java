package ua.fictionallibrary.digital_lib.user;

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
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import ua.fictionallibrary.digital_lib.common.OnCreate;
import ua.fictionallibrary.digital_lib.common.OnUpdate;
import ua.fictionallibrary.digital_lib.user.dto.UserAdminUpdateRequest;
import ua.fictionallibrary.digital_lib.user.dto.UserRequest;
import ua.fictionallibrary.digital_lib.user.dto.UserResponse;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Користувачі", description = "Керування створенням, редагуванням та отриманням користувачів (видалення не підтримується)")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping
    @Operation(summary = "Створити нового користувача",
            description = "Читача можна створити без дозволів, користувачів з іншими ролями — тільки адміністратор")
    @ApiResponse(responseCode = "201", description = "Користувача успішно створено")
    @ApiResponse(responseCode = "400", description = "Некоректні вхідні дані запиту", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "Створення користувача з цією роллю потребує автентифікації", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Створювати користувачів з цією роллю може тільки адміністратор", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Користувач з вказаним логіном уже існує", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @PreAuthorize("hasRole('ADMIN') || #userRequest.role().name() == 'READER'")
    public ResponseEntity<UserResponse> createUser(@Validated(OnCreate.class) @RequestBody UserRequest userRequest,
                                                   Authentication auth) {
        final var response = userService.addUser(userRequest, isAdmin(auth));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(response.id()).toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping("/{id}")
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasRole('ADMIN') or @userAccess.isSelf(#id, authentication)")
    @Operation(summary = "Отримати користувача за ID", description = "Повертає повні не конфіденційні дані користувача. Доступно адміністратору або самому користувачу")
    @ApiResponse(responseCode = "200", description = "Користувача знайдено")
    @ApiResponse(responseCode = "403", description = "Переглядати чужий профіль може тільки адміністратор", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Користувача з вказаним ID не знайдено", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<UserResponse> getUserById(@PathVariable UUID id) {
        final var response = userService.getUser(id);
        return ResponseEntity.ok(response);
    }

    @GetMapping
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Отримати сторінку користувачів",
            description = "Фільтри: role — роль, q — частина ПІБ або логіна без урахування регістру")
    @ApiResponse(responseCode = "200", description = "Сторінку користувачів успішно отримано")
    @ApiResponse(responseCode = "400", description = "Сортування за непідтримуваним полем", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<PagedModel<UserResponse>> getUsers(@RequestParam(required = false) UserRole role,
                                                             @RequestParam(required = false) String q,
                                                             @ParameterObject Pageable pageable) {
        return ResponseEntity.ok(new PagedModel<>(userService.getAllUsers(role, q, pageable)));
    }

    @PutMapping("/{id}")
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasRole('ADMIN') or @userAccess.isSelf(#id, authentication)")
    @Operation(summary = "Оновити дані користувача",
            description = "Роль і статус активності змінюються лише адміністратором; для інших користувачів ці поля ігноруються")
    @ApiResponse(responseCode = "200", description = "Користувача успішно оновлено")
    @ApiResponse(responseCode = "400", description = "Некоректні вхідні дані запиту", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Користувача не знайдено", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Користувач з вказаним логіном уже існує", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422", description = "Адміністратор не може деактивувати сам себе", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<UserResponse> updateUser(@PathVariable UUID id, @Validated(OnUpdate.class) @RequestBody UserRequest userRequest,
                                                   @AuthenticationPrincipal(expression = "id") UUID actorId, Authentication auth) {
        final var response = userService.updateUser(id, userRequest, actorId, isAdmin(auth));
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{id}")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Змінити роль або статус активності користувача",
            description = "Тільки для адміністратора. Пароль та інші дані не змінюються; відсутні поля лишаються без змін")
    @ApiResponse(responseCode = "200", description = "Користувача успішно оновлено")
    @ApiResponse(responseCode = "400", description = "Некоректні вхідні дані запиту", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Змінювати роль і статус може тільки адміністратор", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Користувача не знайдено", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422", description = "Адміністратор не може деактивувати сам себе", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<UserResponse> updateRoleAndStatus(@PathVariable UUID id, @RequestBody UserAdminUpdateRequest request,
                                                            @AuthenticationPrincipal(expression = "id") UUID actorId) {
        return ResponseEntity.ok(userService.updateRoleAndStatus(id, request.role(), request.isActive(), actorId));
    }

    private static boolean isAdmin(Authentication auth) {
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
