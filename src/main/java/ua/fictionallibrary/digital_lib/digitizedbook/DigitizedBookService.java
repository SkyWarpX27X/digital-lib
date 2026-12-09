package ua.fictionallibrary.digital_lib.digitizedbook;

import org.jspecify.annotations.Nullable;
import org.springframework.web.multipart.MultipartFile;
import ua.fictionallibrary.digital_lib.security.Viewer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import ua.fictionallibrary.digital_lib.common.BookFilter;
import ua.fictionallibrary.digital_lib.common.BookFilterOptions;
import ua.fictionallibrary.digital_lib.digitizedbook.dto.DigitizedBookRequest;
import ua.fictionallibrary.digital_lib.digitizedbook.dto.DigitizedBookResponse;
import ua.fictionallibrary.digital_lib.digitizedbook.dto.MissingStorageFile;
import ua.fictionallibrary.digital_lib.digitizedbook.dto.StoredFile;

import java.net.URL;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface DigitizedBookService {
    DigitizedBookResponse getDigitizedBook(UUID id, @Nullable Viewer viewer);
    Page<DigitizedBookResponse> getAllDigitizedBooks(BookFilter filter, Pageable pageable, @Nullable Viewer viewer);
    List<DigitizedBookResponse> getDigitizedBooks(Collection<UUID> ids, @Nullable Viewer viewer);
    DigitizedBookResponse addDigitizedBook(DigitizedBookRequest request, UUID physicalBookId, MultipartFile pdf,
                                           MultipartFile cover);
    DigitizedBookResponse updateDigitizedBook(UUID id, DigitizedBookRequest request);
    DigitizedBookResponse updateCover(UUID id, MultipartFile cover);
    void deleteDigitizedBook(UUID id);
    StoredFile getPdf(UUID id, @Nullable Viewer viewer);
    StoredFile getCover(UUID id);
    URL getPdfDownloadUrl(UUID id, Duration ttl);
    BookFilterOptions getFilterOptions();
    BookFilterOptions refreshFilterOptions();
    boolean exists(UUID id);
    void cleanupOrphanedFiles(Duration minAge);
    List<MissingStorageFile> checkStorageIntegrity();
}
