package ua.fictionallibrary.digital_lib.coveranalysis.dto;

import java.util.List;

public record BookMetadataSuggestion(
        String name,
        List<String> authors,
        String topic,
        Integer publishingYear,
        String language,
        String resourceType,
        Double confidence,
        String notes
) {
    public BookMetadataSuggestion {
        authors = (authors != null) ? List.copyOf(authors) : List.of();
    }

    public static BookMetadataSuggestion empty() {
        return new BookMetadataSuggestion(null, List.of(), null, null, null, null, null, null);
    }
}
