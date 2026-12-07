package ua.fictionallibrary.digital_lib.physicalbook;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.UUID;

public interface PhysicalBookImportErrorRepository extends JpaRepository<PhysicalBookImportError, UUID> {
    long deleteByCreatedAtBefore(Instant before);

    Page<PhysicalBookImportError> findByExecutionId(long executionId, Pageable pageable);
}
