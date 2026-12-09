package ua.fictionallibrary.digital_lib.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ua.fictionallibrary.digital_lib.physicalbook.BookAuthorRow;
import ua.fictionallibrary.digital_lib.physicalbook.PhysicalBookRepository;
import ua.fictionallibrary.digital_lib.physicalbook.implementations.*;
import ua.fictionallibrary.digital_lib.common.ModernBookValidationStrategy;
import ua.fictionallibrary.digital_lib.common.OldBookValidationStrategy;

import java.time.Year;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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

        assertThat(item).isNotNull();
        assertThat(item.book().getName()).isEqualTo("Назва");
        assertThat(item.book().getDescription()).isEqualTo("Опис");
        assertThat(item.book().getPublishingYear()).isEqualTo(Year.of(2001));
        assertThat(item.book().getResourceType()).isEqualTo("Книга");
        assertThat(item.authorNames()).isEqualTo(List.of("А", "Б"));
    }

    @Test
    void rejectsEmptyAndTooLongFields() {
        assertThatExceptionOfType(InvalidCsvRowException.class).isThrownBy(() -> processor.process(valid(" ", "А")));
        assertThatExceptionOfType(InvalidCsvRowException.class)
                .isThrownBy(() -> processor.process(valid("x".repeat(101), "А")));
        assertThatExceptionOfType(InvalidCsvRowException.class)
                .isThrownBy(() -> processor.process(valid("Назва", " | ")));
        assertThatExceptionOfType(InvalidCsvRowException.class)
                .isThrownBy(() -> processor.process(row(2, "Назва", "А", "x".repeat(501), "Тема", "2001", "Українська", "Книга")));
        assertThatExceptionOfType(InvalidCsvRowException.class)
                .isThrownBy(() -> processor.process(row(2, "Назва", "А", "Опис", "x".repeat(101), "2001", "Українська", "Книга")));
        assertThatExceptionOfType(InvalidCsvRowException.class)
                .isThrownBy(() -> processor.process(row(2, "Назва", "А", "Опис", "Тема", "2001", "x".repeat(31), "Книга")));
    }

    @Test
    void rejectsBadAndFutureYear() {
        assertThatExceptionOfType(InvalidCsvRowException.class)
                .isThrownBy(() -> processor.process(row(2, "Назва", "А", "Опис", "Тема", "рік", "Українська", "Книга")));
        String nextYear = Year.now(ZoneOffset.UTC).plusYears(1).toString();
        assertThatExceptionOfType(InvalidCsvRowException.class)
                .isThrownBy(() -> processor.process(row(2, "Назва", "А", "Опис", "Тема", nextYear, "Українська", "Книга")));
    }

    @Test
    void rejectsUnknownResourceTypeAndStrategyViolations() {
        assertThatThrownBy(() -> processor.process(row(2, "Назва", "А", "Опис", "Тема", "2001", "Українська", "Журнал")))
                .isInstanceOf(InvalidCsvRowException.class)
                .hasMessageContaining("Журнал");
        assertThatExceptionOfType(InvalidCsvRowException.class)
                .isThrownBy(() -> processor.process(row(2, "Назва", "А", "Опис", "Тема", "1700", "Латина", "Книга")));
        assertThatExceptionOfType(InvalidCsvRowException.class)
                .isThrownBy(() -> processor.process(row(2, "Назва", "А", "Опис", "Тема", "2001", "Латина", "Стародрук")));
    }

    @Test
    void filtersDuplicateOfCatalogueIgnoringCase() {
        assertThat(processor.process(row(2, "кобзар", "ТАРАС ШЕВЧЕНКО", "Опис", "Тема", "1840", "Українська", "Книга")))
                .isNull();
        assertThat(processor.process(row(3, "Без авторів", "А", "Опис", "Тема", "1900", "Українська", "Книга")))
                .isNotNull();
    }

    @Test
    void filtersDuplicateWithinFileRegardlessOfAuthorOrder() {
        assertThat(processor.process(valid("Назва", "А|Б"))).isNotNull();
        assertThat(processor.process(valid("НАЗВА", "б|а"))).isNull();
        assertThat(processor.process(valid("Назва", "А"))).isNotNull();
    }
}
