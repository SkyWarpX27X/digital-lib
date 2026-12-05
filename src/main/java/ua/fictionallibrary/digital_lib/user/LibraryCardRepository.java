package ua.fictionallibrary.digital_lib.user;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface LibraryCardRepository extends JpaRepository<LibraryCard, UUID> {
    Optional<LibraryCard> findByOwnerId(UUID userId);
    boolean existsByOwnerId(UUID userId);

    String FILTER = """
            WHERE (:q IS NULL OR LOWER(c.user.surname) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%')) OR LOWER(c.user.name) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(c.user.patronymic) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%')) OR LOWER(c.email) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%')))
            """;

    @Query(value = "SELECT c FROM LibraryCard c JOIN FETCH c.user " + FILTER,
            countQuery = "SELECT count(c) FROM LibraryCard c " + FILTER)
    Page<LibraryCard> searchWithOwner(@Nullable String q, Pageable pageable);

}
