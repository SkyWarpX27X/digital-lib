package ua.fictionallibrary.digital_lib.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ua.fictionallibrary.digital_lib.physicalbook.BookAuthorRow;
import ua.fictionallibrary.digital_lib.physicalbook.PhysicalBookRepository;
import ua.fictionallibrary.digital_lib.physicalbook.implementations.*;

import java.time.Year;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PhysicalBookImportProcessorTest {
    @Mock
    PhysicalBookRepository repository;

    PhysicalBookImportProcessor processor;

    @BeforeEach
    void setUp() {
        UUID existing = UUID.randomUUID();
        when(repository.findAllBookAuthorRows()).thenReturn(List.of(
                new BookAuthorRow(existing, "Кобзар", Year.of(1840), "Тарас Шевченко"),
                new BookAuthorRow(UUID.randomUUID(), "Без авторів", Year.of(1900), null)));
        processor = new PhysicalBookImportProcessor(repository,
                List.of(new ModernBookValidationStrategy(), new OldBookValidationStrategy()));
        processor.beforeStep(null);
    }

    private static PhysicalBookCsvRow row(long line, String name, String authors, String description, String topic,
                                          String year, String language, String type) {
        return new PhysicalBookCsvRow(line, "raw", name, authors, description, topic, year, language, type);
    }

    private static PhysicalBookCsvRow valid(String name, String authors) {
        return row(2, name, authors, "Опис", "Тема", "2001", "Українська", "Книга");
    }

    @Test
    void trimsFieldsAndSplitsAuthors() {
        ImportItem item = processor.process(row(2, "  Назва ", " А | Б |", " Опис ", " Тема ", " 2001 ", " Українська ", " Книга "));

        assertNotNull(item);
        assertEquals("Назва", item.book().getName());
        assertEquals("Опис", item.book().getDescription());
        assertEquals(Year.of(2001), item.book().getPublishingYear());
        assertEquals("Книга", item.book().getResourceType());
        assertEquals(List.of("А", "Б"), item.authorNames());
    }

    @Test
    void rejectsEmptyAndTooLongFields() {
        assertThrows(InvalidCsvRowException.class, () -> processor.process(valid(" ", "А")));
        assertThrows(InvalidCsvRowException.class, () -> processor.process(valid("x".repeat(101), "А")));
        assertThrows(InvalidCsvRowException.class, () -> processor.process(valid("Назва", " | ")));
        assertThrows(InvalidCsvRowException.class,
                () -> processor.process(row(2, "Назва", "А", "x".repeat(251), "Тема", "2001", "Українська", "Книга")));
        assertThrows(InvalidCsvRowException.class,
                () -> processor.process(row(2, "Назва", "А", "Опис", "x".repeat(101), "2001", "Українська", "Книга")));
        assertThrows(InvalidCsvRowException.class,
                () -> processor.process(row(2, "Назва", "А", "Опис", "Тема", "2001", "x".repeat(31), "Книга")));
    }

    @Test
    void rejectsBadAndFutureYear() {
        assertThrows(InvalidCsvRowException.class,
                () -> processor.process(row(2, "Назва", "А", "Опис", "Тема", "рік", "Українська", "Книга")));
        String nextYear = Year.now(ZoneOffset.UTC).plusYears(1).toString();
        assertThrows(InvalidCsvRowException.class,
                () -> processor.process(row(2, "Назва", "А", "Опис", "Тема", nextYear, "Українська", "Книга")));
    }

    @Test
    void rejectsUnknownResourceTypeAndStrategyViolations() {
        InvalidCsvRowException unknown = assertThrows(InvalidCsvRowException.class,
                () -> processor.process(row(2, "Назва", "А", "Опис", "Тема", "2001", "Українська", "Журнал")));
        assertTrue(unknown.getMessage().contains("Журнал"));
        assertThrows(InvalidCsvRowException.class,
                () -> processor.process(row(2, "Назва", "А", "Опис", "Тема", "1700", "Латина", "Книга")));
        assertThrows(InvalidCsvRowException.class,
                () -> processor.process(row(2, "Назва", "А", "Опис", "Тема", "2001", "Латина", "Стародрук")));
    }

    @Test
    void filtersDuplicateOfCatalogueIgnoringCase() {
        assertNull(processor.process(row(2, "кобзар", "ТАРАС ШЕВЧЕНКО", "Опис", "Тема", "1840", "Українська", "Книга")));
        assertNotNull(processor.process(row(3, "Без авторів", "А", "Опис", "Тема", "1900", "Українська", "Книга")));
    }

    @Test
    void filtersDuplicateWithinFileRegardlessOfAuthorOrder() {
        assertNotNull(processor.process(valid("Назва", "А|Б")));
        assertNull(processor.process(valid("НАЗВА", "б|а")));
        assertNotNull(processor.process(valid("Назва", "А")));
    }
}
