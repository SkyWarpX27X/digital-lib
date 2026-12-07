package ua.fictionallibrary.digital_lib.physicalbook;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import ua.fictionallibrary.digital_lib.common.BookFilter;
import ua.fictionallibrary.digital_lib.common.BookFilterOptions;
import ua.fictionallibrary.digital_lib.physicalbook.dto.PhysicalBookRequest;
import ua.fictionallibrary.digital_lib.physicalbook.dto.PhysicalBookResponse;

import java.util.UUID;

public interface PhysicalBookService {
    PhysicalBookResponse addPhysicalBook(PhysicalBookRequest request);
    PhysicalBookResponse updatePhysicalBook(UUID id, PhysicalBookRequest request);
    PhysicalBookResponse getPhysicalBook(UUID id);
    Page<PhysicalBookResponse> getAllPhysicalBooks(BookFilter filter, Pageable pageable);
    void deletePhysicalBook(UUID id);
    BookFilterOptions getFilterOptions();
    BookFilterOptions refreshFilterOptions();
    boolean exists(UUID id);
}