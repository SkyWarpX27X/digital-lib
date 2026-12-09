package ua.fictionallibrary.digital_lib.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import ua.fictionallibrary.digital_lib.security.Viewer;
import ua.fictionallibrary.digital_lib.author.Author;
import ua.fictionallibrary.digital_lib.bookorder.BookOrderCreatedEvent;
import ua.fictionallibrary.digital_lib.bookorder.BookOrderRepository;
import ua.fictionallibrary.digital_lib.bookorder.BookOrderService;
import ua.fictionallibrary.digital_lib.bookorder.UpdateStatusCommand;
import ua.fictionallibrary.digital_lib.bookorder.dto.BookOrderRequest;
import ua.fictionallibrary.digital_lib.bookorder.implementations.BookOrderServiceImpl;
import ua.fictionallibrary.digital_lib.bookorder.BookOrder;
import ua.fictionallibrary.digital_lib.bookorder.dto.BookOrderResponse;
import ua.fictionallibrary.digital_lib.starter.exception.DuplicateException;
import ua.fictionallibrary.digital_lib.exception.InvalidOrderUpdateException;
import ua.fictionallibrary.digital_lib.exception.LibraryCardNotFoundException;
import ua.fictionallibrary.digital_lib.user.LibraryCardService;
import ua.fictionallibrary.digital_lib.physicalbook.PhysicalBook;
import ua.fictionallibrary.digital_lib.physicalbook.PhysicalBookRepository;
import ua.fictionallibrary.digital_lib.physicalbook.PhysicalBookService;
import ua.fictionallibrary.digital_lib.user.User;
import ua.fictionallibrary.digital_lib.user.UserRepository;
import ua.fictionallibrary.digital_lib.user.UserRole;

import java.time.Year;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookOrderServiceImplTest {
    @Mock
    BookOrderRepository repository;
    @Mock
    ApplicationEventPublisher eventPublisher;
    @Mock
    PhysicalBookService physicalBookService;
    @Mock
    LibraryCardService libraryCardService;
    @Mock
    UserRepository userRepository;
    @Mock
    PhysicalBookRepository bookRepository;
    User user;
    PhysicalBook book;
    BookOrderService service;

    @BeforeEach
    void setUp() {
        service = new BookOrderServiceImpl(repository, userRepository, bookRepository, eventPublisher, libraryCardService);
        user = new User("john", "123", "John", "Doe", null, UserRole.READER, true);
        book = new PhysicalBook("Book", Set.of(new Author("John")), "Desc", "topic", Year.of(2020), "eng", "resourceType");
    }

    @Test
    void addBookOrder_withLibraryCard_savesOrder() {
        UUID bookId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        BookOrderRequest request = new BookOrderRequest("123@gmail.com", bookId, true);
        when(repository.existsByUserIdAndBookIdAndIsOpenTrue(userId, bookId)).thenReturn(false);
        when(libraryCardService.exists(userId)).thenReturn(true);
        when(userRepository.getReferenceById(userId)).thenReturn(user);
        when(bookRepository.findById(bookId)).thenReturn(Optional.ofNullable(book));
        when(repository.save(any(BookOrder.class))).thenAnswer(i -> i.getArgument(0));

        BookOrderResponse response = service.addBookOrder(request, userId);
        assertThat(response).isNotNull();
        ArgumentCaptor<BookOrder> orderCaptor = ArgumentCaptor.forClass(BookOrder.class);
        verify(repository).save(orderCaptor.capture());
        BookOrder saved = orderCaptor.getValue();
        assertThat(saved.getBookId()).isEqualTo(bookId);
        assertThat(saved.getUser()).isSameAs(user);
        assertThat(saved.getEmailForDeliver()).isEqualTo("123@gmail.com");
        assertThat(saved.isOpen()).isTrue();
        assertThat(saved.getBookName()).isEqualTo("Book");
        assertThat(saved.getBookAuthors()).isEqualTo("John");
        assertThat(response.creatorName()).isEqualTo("John Doe");

        ArgumentCaptor<BookOrderCreatedEvent> eventCaptor = ArgumentCaptor.forClass(BookOrderCreatedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
    }

    @Test
    void addBookOrder_alreadyOrdered_throwsDuplicate() {
        UUID bookId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        BookOrderRequest request = new BookOrderRequest("123@gmail.com", bookId, true);
        when(libraryCardService.exists(userId)).thenReturn(true);
        when(repository.existsByUserIdAndBookIdAndIsOpenTrue(userId, bookId)).thenReturn(true);

        assertThatExceptionOfType(DuplicateException.class).isThrownBy(() -> service.addBookOrder(request, userId));
        verify(repository, never()).save(any(BookOrder.class));
    }

    @Test
    void addBookOrder_withoutLibraryCard_throws() {
        UUID userId = UUID.randomUUID();
        BookOrderRequest request = new BookOrderRequest("123@gmail.com", UUID.randomUUID(), true);
        when(libraryCardService.exists(userId)).thenReturn(false);

        assertThatExceptionOfType(LibraryCardNotFoundException.class)
                .isThrownBy(() -> service.addBookOrder(request, userId));
    }

    @Test
    void updateStatus_openOrder_closesIt() {
        UUID orderId = UUID.randomUUID();
        when(repository.findById(orderId)).thenReturn(Optional.of(
                new BookOrder(user, "123@gmail.com", UUID.randomUUID(), true)));
        when(repository.save(any(BookOrder.class))).thenAnswer(i -> i.getArgument(0));

        BookOrderResponse response = service.updateStatus(orderId, new UpdateStatusCommand(false));
        assertThat(response).isNotNull();
        assertThat(response.isOpen()).isFalse();
    }

    @Test
    void updateStatus_reopenClosedOrder_throws() {
        UUID orderId = UUID.randomUUID();
        when(repository.findById(orderId)).thenReturn(Optional.of(
                new BookOrder(user, "123@gmail.com", UUID.randomUUID(), false)));

        UpdateStatusCommand reopen = new UpdateStatusCommand(true);
        assertThatExceptionOfType(InvalidOrderUpdateException.class)
                .isThrownBy(() -> service.updateStatus(orderId, reopen));
    }

    private UUID givenOrderOf(User owner) {
        owner.setId(UUID.randomUUID());
        UUID orderId = UUID.randomUUID();
        when(repository.findById(orderId)).thenReturn(Optional.of(
                new BookOrder(owner, "123@gmail.com", UUID.randomUUID(), true)));
        return orderId;
    }

    @Test
    void getBookOrder_readerOwnOrder_isAllowed() {
        UUID orderId = givenOrderOf(user);

        BookOrderResponse response = service.getBookOrder(orderId, new Viewer(user.getId(), Set.of(UserRole.READER)));
        assertThat(response.creatorId()).isEqualTo(user.getId());
    }

    @Test
    void getBookOrder_readerForeignOrder_isDenied() {
        UUID orderId = givenOrderOf(user);

        Viewer other = new Viewer(UUID.randomUUID(), Set.of(UserRole.READER));
        assertThatExceptionOfType(AccessDeniedException.class).isThrownBy(() -> service.getBookOrder(orderId, other));
    }

    @Test
    void getBookOrder_deliveryForeignOrder_isAllowed() {
        UUID orderId = givenOrderOf(user);

        Viewer delivery = new Viewer(UUID.randomUUID(), Set.of(UserRole.BOOK_DELIVERY_DEPARTMENT));
        assertThat(service.getBookOrder(orderId, delivery)).isNotNull();
    }

    @Test
    void updateStatus_readerForeignOrder_isDeniedAndNotSaved() {
        UUID orderId = givenOrderOf(user);

        Viewer other = new Viewer(UUID.randomUUID(), Set.of(UserRole.READER));
        assertThatExceptionOfType(AccessDeniedException.class)
                .isThrownBy(() -> service.updateStatus(orderId, new UpdateStatusCommand(false), other));
        verify(repository, never()).save(any(BookOrder.class));
    }

    @Test
    void updateStatus_readerOwnOrder_closesIt() {
        UUID orderId = givenOrderOf(user);
        when(repository.save(any(BookOrder.class))).thenAnswer(i -> i.getArgument(0));

        BookOrderResponse response = service.updateStatus(orderId, new UpdateStatusCommand(false),
                new Viewer(user.getId(), Set.of(UserRole.READER)));
        assertThat(response.isOpen()).isFalse();
    }
}
