package ua.fictionallibrary.digital_lib.bookorder;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface BookOrderRepository extends JpaRepository<BookOrder, UUID> {

    boolean existsByUserIdAndBookIdAndIsOpenTrue(UUID userId, UUID bookId);
    List<BookOrder> findByBookIdAndIsOpenTrue(UUID bookId);
    String FILTER = """
            WHERE (:onlyOpen = false OR e.isOpen = true)
              AND (:q IS NULL OR LOWER(e.bookName) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%')) OR LOWER(e.bookAuthors) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(e.user.name) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%')) OR LOWER(e.user.surname) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%')))
            """;

    @Query(value = "SELECT e FROM BookOrder e JOIN FETCH e.user " + FILTER,
            countQuery = "SELECT count(e) FROM BookOrder e " + FILTER)
    Page<BookOrder> findBooks(boolean onlyOpen, @Nullable String q, Pageable pageable);
    @Query("SELECT e FROM BookOrder e JOIN FETCH e.user WHERE e.user.id = :userId")
    List<BookOrder> findByUserId(UUID userId);
}
