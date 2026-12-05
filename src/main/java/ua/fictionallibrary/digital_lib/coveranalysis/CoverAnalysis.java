package ua.fictionallibrary.digital_lib.coveranalysis;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.Year;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "cover_analyses")
public class CoverAnalysis {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 100)
    private String fileName;

    @Column(nullable = false, length = 10)
    private String contentType;

    @Column(length = 100)
    private String suggestedName;

    @ElementCollection
    @CollectionTable(name = "cover_analysis_suggested_authors", joinColumns = @JoinColumn(name = "analysis_id"))
    @Column
    private List<String> suggestedAuthors;

    @Column(length = 100)
    private String suggestedTopic;

    @Column
    private Year publishingYear;

    @Column(length = 30)
    private String suggestedLanguage;

    @Column(length = 20)
    private String suggestedResourceType;

    @Column(nullable = false)
    private Double confidence;

    @Column(nullable = false)
    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private AnalysisStatus status;

    @Column(length = 250)
    private String errorMessage;

    @Column(nullable = false)
    private Long processingMs;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private UUID createdBy;

    protected CoverAnalysis() {}

    public CoverAnalysis(String fileName, String contentType, String suggestedName,
                         List<String> suggestedAuthors, String suggestedTopic, Year publishingYear,
                         String suggestedLanguage, String suggestedResourceType, Double confidence, String notes,
                         AnalysisStatus status, String errorMessage, Long processingMs, Instant createdAt,
                         UUID createdBy) {
        this.fileName = fileName;
        this.contentType = contentType;
        this.suggestedName = suggestedName;
        this.suggestedAuthors = suggestedAuthors;
        this.suggestedTopic = suggestedTopic;
        this.publishingYear = publishingYear;
        this.suggestedLanguage = suggestedLanguage;
        this.suggestedResourceType = suggestedResourceType;
        this.confidence = confidence;
        this.notes = notes;
        this.status = status;
        this.errorMessage = errorMessage;
        this.processingMs = processingMs;
        this.createdAt = createdAt;
        this.createdBy = createdBy;
    }

    public UUID getId() {
        return id;
    }

    public String getFileName() {
        return fileName;
    }

    public String getContentType() {
        return contentType;
    }

    public String getSuggestedName() {
        return suggestedName;
    }

    public List<String> getSuggestedAuthors() {
        return suggestedAuthors;
    }

    public String getSuggestedTopic() {
        return suggestedTopic;
    }

    public Year getPublishingYear() {
        return publishingYear;
    }

    public String getSuggestedLanguage() {
        return suggestedLanguage;
    }

    public String getSuggestedResourceType() {
        return suggestedResourceType;
    }

    public Double getConfidence() {
        return confidence;
    }

    public String getNotes() {
        return notes;
    }

    public AnalysisStatus getStatus() {
        return status;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public Long getProcessingMs() {
        return processingMs;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public void setSuggestedName(String suggestedName) {
        this.suggestedName = suggestedName;
    }

    public void setSuggestedAuthors(List<String> suggestedAuthors) {
        this.suggestedAuthors = suggestedAuthors;
    }

    public void setSuggestedTopic(String suggestedTopic) {
        this.suggestedTopic = suggestedTopic;
    }

    public void setPublishingYear(Year publishingYear) {
        this.publishingYear = publishingYear;
    }

    public void setSuggestedLanguage(String suggestedLanguage) {
        this.suggestedLanguage = suggestedLanguage;
    }

    public void setSuggestedResourceType(String suggestedResourceType) {
        this.suggestedResourceType = suggestedResourceType;
    }

    public void setConfidence(Double confidence) {
        this.confidence = confidence;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public void setStatus(AnalysisStatus status) {
        this.status = status;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public void setProcessingMs(Long processingMs) {
        this.processingMs = processingMs;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public void setCreatedBy(UUID createdBy) {
        this.createdBy = createdBy;
    }
}
