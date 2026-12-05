package ua.fictionallibrary.digital_lib.user;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import ua.fictionallibrary.digital_lib.user.dto.LibraryCardOverviewResponse;
import ua.fictionallibrary.digital_lib.user.dto.LibraryCardRequest;
import ua.fictionallibrary.digital_lib.user.dto.LibraryCardResponse;

import java.util.UUID;

public interface LibraryCardService {
    LibraryCardResponse getLibraryCard(UUID userId);
    Page<LibraryCardOverviewResponse> getAllLibraryCards(@Nullable String q, Pageable pageable);
    LibraryCardResponse addLibraryCard(UUID userId, LibraryCardRequest card);
    LibraryCardResponse updateLibraryCard(UUID userId, LibraryCardRequest card);
    String getEmail(UUID userId);
    void deleteLibraryCard(UUID userId);
    boolean exists(UUID userId);
}
