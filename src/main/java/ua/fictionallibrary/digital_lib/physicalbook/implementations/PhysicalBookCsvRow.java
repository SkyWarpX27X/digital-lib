package ua.fictionallibrary.digital_lib.physicalbook.implementations;

public record PhysicalBookCsvRow(
        long lineNumber,
        String rawLine,
        String name,
        String authors,
        String description,
        String topic,
        String publishingYear,
        String language,
        String resourceType
) {
}
