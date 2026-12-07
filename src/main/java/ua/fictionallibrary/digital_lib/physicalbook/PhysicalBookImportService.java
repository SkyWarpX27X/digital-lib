package ua.fictionallibrary.digital_lib.physicalbook;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;
import ua.fictionallibrary.digital_lib.common.JobStarted;
import ua.fictionallibrary.digital_lib.physicalbook.dto.ImportErrorResponse;
import ua.fictionallibrary.digital_lib.physicalbook.dto.ImportStatusResponse;

import java.util.UUID;

public interface PhysicalBookImportService {
    JobStarted startImport(MultipartFile file, UUID userId);
    ImportStatusResponse getStatus(long executionId);
    Page<ImportErrorResponse> getErrors(long executionId, Pageable pageable);
}
