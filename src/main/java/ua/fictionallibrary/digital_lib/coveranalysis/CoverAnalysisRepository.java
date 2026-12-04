package ua.fictionallibrary.digital_lib.coveranalysis;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import ua.fictionallibrary.digital_lib.coveranalysis.dto.CoverAnalysisResponse;

import java.util.UUID;

public interface CoverAnalysisRepository extends JpaRepository<CoverAnalysis, UUID> {
    Page<CoverAnalysis> findByStatus(AnalysisStatus status, Pageable pageable);
}
