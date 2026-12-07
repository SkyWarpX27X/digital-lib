package ua.fictionallibrary.digital_lib.physicalbook.implementations;

import ua.fictionallibrary.digital_lib.physicalbook.PhysicalBook;

import java.util.List;

public record ImportItem(PhysicalBook book, List<String> authorNames) {
}
