package ua.fictionallibrary.digital_lib.digitizedbook;

import ua.fictionallibrary.digital_lib.common.JobStarted;
import ua.fictionallibrary.digital_lib.digitizedbook.dto.ExportStatusResponse;
import ua.fictionallibrary.digital_lib.digitizedbook.dto.StoredFile;

import java.util.UUID;

public interface DigitizedBookExportService {
    JobStarted startExport(UUID userId);
    ExportStatusResponse getStatus(long executionId);
    StoredFile getFile(long executionId);
}
