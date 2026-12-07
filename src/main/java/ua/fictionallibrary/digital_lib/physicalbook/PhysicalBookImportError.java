package ua.fictionallibrary.digital_lib.physicalbook;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "physical_book_import_errors", indexes = @Index(columnList = "executionId, lineNumber"))
public class PhysicalBookImportError {
    static final int RAW_LINE_LENGTH = 1000;
    static final int REASON_LENGTH = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(nullable = false)
    private long executionId;
    @Column(nullable = false)
    private long lineNumber;
    @Column(nullable = false, length = RAW_LINE_LENGTH)
    private String rawLine;
    @Column(nullable = false, length = REASON_LENGTH)
    private String reason;
    @Column(nullable = false)
    private Instant createdAt;

    protected PhysicalBookImportError() {}

    public PhysicalBookImportError(long executionId, long lineNumber, String rawLine, String reason) {
        this.executionId = executionId;
        this.lineNumber = lineNumber;
        this.rawLine = truncate(rawLine, RAW_LINE_LENGTH);
        this.reason = truncate(reason, REASON_LENGTH);
        this.createdAt = Instant.now();
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }

    public long getExecutionId() {
        return executionId;
    }

    public long getLineNumber() {
        return lineNumber;
    }

    public String getRawLine() {
        return rawLine;
    }

    public String getReason() {
        return reason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
