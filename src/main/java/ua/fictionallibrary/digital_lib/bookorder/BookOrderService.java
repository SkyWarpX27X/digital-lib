package ua.fictionallibrary.digital_lib.bookorder;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import ua.fictionallibrary.digital_lib.bookorder.dto.BookOrderRequest;
import ua.fictionallibrary.digital_lib.bookorder.dto.BookOrderResponse;
import ua.fictionallibrary.digital_lib.security.Viewer;

import java.util.List;
import java.util.UUID;

public interface BookOrderService {
    BookOrderResponse addBookOrder(BookOrderRequest request, UUID creatorId);
    Page<BookOrderResponse> getBookOrders(boolean onlyOpen, @Nullable String q, Pageable pageable);
    List<BookOrderResponse> getUserBookOrders(UUID userId);
    BookOrderResponse getBookOrder(UUID id, Viewer viewer);
    BookOrderResponse updateStatus(UUID id, UpdateStatusCommand command);
    BookOrderResponse updateStatus(UUID id, UpdateStatusCommand command, Viewer viewer);
}
