package ua.fictionallibrary.digital_lib.physicalbook;

import java.time.Year;
import java.util.UUID;

public record BookAuthorRow(UUID bookId, String name, Year publishingYear, String author) {
}
