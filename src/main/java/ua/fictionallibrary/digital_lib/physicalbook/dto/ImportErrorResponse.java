package ua.fictionallibrary.digital_lib.physicalbook.dto;

public record ImportErrorResponse(long lineNumber, String rawLine, String reason) {
}
