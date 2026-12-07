package ua.fictionallibrary.digital_lib.physicalbook.implementations;

import org.springframework.batch.core.listener.SkipListener;
import org.springframework.batch.core.listener.StepExecutionListener;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.infrastructure.item.file.FlatFileParseException;
import ua.fictionallibrary.digital_lib.physicalbook.PhysicalBookImportError;
import ua.fictionallibrary.digital_lib.physicalbook.PhysicalBookImportErrorRepository;

public class ImportSkipListener implements SkipListener<PhysicalBookCsvRow, ImportItem>, StepExecutionListener {
    private final PhysicalBookImportErrorRepository errors;
    private long jobExecutionId;

    public ImportSkipListener(PhysicalBookImportErrorRepository errors) {
        this.errors = errors;
    }

    @Override
    public void beforeStep(StepExecution stepExecution) {
        jobExecutionId = stepExecution.getJobExecutionId();
    }

    @Override
    public void onSkipInRead(Throwable t) {
        if (t instanceof FlatFileParseException e) {
            String reason = e.getCause() != null ? e.getCause().getMessage() : e.getMessage();
            errors.save(new PhysicalBookImportError(jobExecutionId, e.getLineNumber(), e.getInput(),
                    "Не вдалося розібрати рядок: " + reason));
        }
    }

    @Override
    public void onSkipInProcess(PhysicalBookCsvRow row, Throwable t) {
        errors.save(new PhysicalBookImportError(jobExecutionId, row.lineNumber(), row.rawLine(), t.getMessage()));
    }
}
