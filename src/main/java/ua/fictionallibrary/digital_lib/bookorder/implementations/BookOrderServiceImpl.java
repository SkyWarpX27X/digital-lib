package ua.fictionallibrary.digital_lib.bookorder.implementations;

import org.springframework.context.ApplicationEventPublisher;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import ua.fictionallibrary.digital_lib.common.PageRequests;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.fictionallibrary.digital_lib.audit.AuditAction;
import ua.fictionallibrary.digital_lib.bookorder.BookOrderCreatedEvent;
import ua.fictionallibrary.digital_lib.bookorder.BookOrderRepository;
import ua.fictionallibrary.digital_lib.bookorder.BookOrderService;
import ua.fictionallibrary.digital_lib.bookorder.UpdateStatusCommand;
import ua.fictionallibrary.digital_lib.bookorder.BookOrder;
import ua.fictionallibrary.digital_lib.bookorder.dto.BookOrderRequest;
import ua.fictionallibrary.digital_lib.starter.exception.DataNotFoundException;
import ua.fictionallibrary.digital_lib.starter.exception.DuplicateException;
import ua.fictionallibrary.digital_lib.exception.InvalidOrderUpdateException;
import ua.fictionallibrary.digital_lib.bookorder.dto.BookOrderResponse;
import ua.fictionallibrary.digital_lib.exception.LibraryCardNotFoundException;
import ua.fictionallibrary.digital_lib.user.LibraryCardService;
import ua.fictionallibrary.digital_lib.physicalbook.PhysicalBook;
import ua.fictionallibrary.digital_lib.physicalbook.PhysicalBookRepository;
import ua.fictionallibrary.digital_lib.security.Viewer;
import ua.fictionallibrary.digital_lib.user.User;
import ua.fictionallibrary.digital_lib.user.UserRole;
import org.springframework.security.access.AccessDeniedException;
import ua.fictionallibrary.digital_lib.user.UserRepository;
import ua.fictionallibrary.digital_lib.author.Author;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
public class BookOrderServiceImpl implements BookOrderService {
    private static final String CREATED_AT = "createdAt";

    private final BookOrderRepository bookOrderRepository;
    private final UserRepository userRepository;
    private final PhysicalBookRepository physicalBookRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final LibraryCardService libraryCardService;

    public BookOrderServiceImpl(BookOrderRepository repository, UserRepository userRepository, PhysicalBookRepository physicalBookRepository, ApplicationEventPublisher eventPublisher, LibraryCardService libraryCardService) {
        this.bookOrderRepository = repository;
        this.userRepository = userRepository;
        this.physicalBookRepository = physicalBookRepository;
        this.eventPublisher = eventPublisher;
        this.libraryCardService = libraryCardService;
    }

    @Override
    @AuditAction
    public BookOrderResponse addBookOrder(BookOrderRequest request, UUID creatorId) {
        if (!libraryCardService.exists(creatorId))
            throw new LibraryCardNotFoundException("User with id " + creatorId + " do not have library card and cannot place book orders");
        if (bookOrderRepository.existsByUserIdAndBookIdAndIsOpenTrue(creatorId, request.book()))
            throw new DuplicateException("User already has an open order for book with id " + request.book());
        PhysicalBook book = physicalBookRepository.findById(request.book())
                .orElseThrow(() -> new DataNotFoundException(
                        "Failed to create order, not found book with id " + request.book()));
        User user = userRepository.getReferenceById(creatorId);
        String email = request.emailForDelivery() == null || request.emailForDelivery().isBlank() ? null : request.emailForDelivery();
        BookOrder order = new BookOrder(user, email, request.book(), request.isOpen());
        order.setBook(book.getName(), book.getAuthors().stream().map(Author::getName).sorted().collect(Collectors.joining(", ")));
        if (order.getEmailForDeliver() == null)
            order.setEmailForDeliver(libraryCardService.getEmail(creatorId));
        BookOrder savedOrder = bookOrderRepository.save(order);
        eventPublisher.publishEvent(new BookOrderCreatedEvent(
                savedOrder.getId(),
                user.getId(),
                savedOrder.getEmailForDeliver(),
                savedOrder.getBookId()
        ));
        return toResponse(savedOrder);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<BookOrderResponse> getBookOrders(boolean onlyOpen, @Nullable String q, Pageable pageable) {
        Pageable sorted = PageRequests.sorted(pageable, Sort.by(Sort.Order.desc(CREATED_AT).nullsLast()),
                Map.of(CREATED_AT, CREATED_AT, "bookName", "bookName"));
        String query = (q == null || q.isBlank()) ? null : q.trim();
        return bookOrderRepository.findBooks(onlyOpen, query, sorted).map(this::toResponse);
    }

    @Override
    public List<BookOrderResponse> getUserBookOrders(UUID userId) {
        return bookOrderRepository.findByUserId(userId).stream().map(this::toResponse).toList();
    }

    @Override
    public BookOrderResponse getBookOrder(UUID id, Viewer viewer) {
        BookOrder order = bookOrderRepository.findById(id)
                .orElseThrow(() -> new DataNotFoundException("Not found order with id " + id));
        requireOwnerOrStaff(order, viewer);
        return toResponse(order);
    }

    @Override
    @AuditAction
    public BookOrderResponse updateStatus(UUID id, UpdateStatusCommand command) {
        return applyStatus(findForUpdate(id), command);
    }

    @Override
    @AuditAction
    public BookOrderResponse updateStatus(UUID id, UpdateStatusCommand command, Viewer viewer) {
        BookOrder order = findForUpdate(id);
        requireOwnerOrStaff(order, viewer);
        return applyStatus(order, command);
    }

    private BookOrder findForUpdate(UUID id) {
        return bookOrderRepository.findById(id)
                .orElseThrow(() -> new DataNotFoundException("Failed to update, not found order with id " + id));
    }

    private static void requireOwnerOrStaff(BookOrder order, Viewer viewer) {
        boolean staff = viewer.has(UserRole.BOOK_DELIVERY_DEPARTMENT) || viewer.has(UserRole.ADMIN);
        if (!staff && !order.getUser().getId().equals(viewer.userId()))
            throw new AccessDeniedException("Reader can access only own orders");
    }

    private BookOrderResponse applyStatus(BookOrder order, UpdateStatusCommand command) {
        if (command.isOpen() && !order.isOpen())
            throw new InvalidOrderUpdateException("Closed order cannot be opened again");
        order.setOpen(command.isOpen());
        return toResponse(bookOrderRepository.save(order));
    }

    private BookOrderResponse toResponse(BookOrder order) {
        User user = order.getUser();
        return new BookOrderResponse(order.getId(), user.getId(), user.getName() + " " + user.getSurname(),
                order.getEmailForDeliver(), order.getBookId(), order.getBookName(), order.getBookAuthors(), order.isOpen(),
                order.getCreatedAt());
    }
}
