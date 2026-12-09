package ua.fictionallibrary.digital_lib.physicalbook.implementations;

import org.springframework.batch.core.listener.StepExecutionListener;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.infrastructure.item.ItemProcessor;
import ua.fictionallibrary.digital_lib.common.Csv;
import ua.fictionallibrary.digital_lib.exception.IllegalResourceTypeException;
import ua.fictionallibrary.digital_lib.physicalbook.BookAuthorRow;
import ua.fictionallibrary.digital_lib.physicalbook.PhysicalBook;
import ua.fictionallibrary.digital_lib.physicalbook.PhysicalBookRepository;
import ua.fictionallibrary.digital_lib.common.ResourceTypeValidationStrategy;

import java.time.Year;
import java.time.ZoneOffset;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class PhysicalBookImportProcessor implements ItemProcessor<PhysicalBookCsvRow, ImportItem>, StepExecutionListener {
    private static final Pattern AUTHOR_SEPARATOR = Pattern.compile(Pattern.quote(Csv.MULTI_VALUE_SEPARATOR));
    private static final char KEY_SEPARATOR = '\u001F';

    private final PhysicalBookRepository repository;
    private final Map<String, ResourceTypeValidationStrategy> strategies;
    private final Set<String> knownKeys = new HashSet<>();

    public PhysicalBookImportProcessor(PhysicalBookRepository repository, List<ResourceTypeValidationStrategy> strategies) {
        this.repository = repository;
        this.strategies = strategies.stream()
                .collect(Collectors.toMap(ResourceTypeValidationStrategy::getResourceType, Function.identity()));
    }

    @Override
    public void beforeStep(StepExecution stepExecution) {
        knownKeys.clear();
        Map<UUID, List<BookAuthorRow>> byBook = repository.findAllBookAuthorRows().stream()
                .collect(Collectors.groupingBy(BookAuthorRow::bookId));
        byBook.values().forEach(rows -> knownKeys.add(key(rows.getFirst().name(), rows.getFirst().publishingYear(),
                rows.stream().map(BookAuthorRow::author).filter(Objects::nonNull).toList())));
    }

    @Override
    public ImportItem process(PhysicalBookCsvRow row) {
        String name = required(row.name(), "назва", 100);
        List<String> authors = row.authors() == null ? List.of() : AUTHOR_SEPARATOR.splitAsStream(row.authors())
                .map(String::trim).filter(a -> !a.isEmpty()).distinct().toList();
        if (authors.isEmpty()) throw new InvalidCsvRowException("Не вказано жодного автора");
        for (String author : authors)
            if (author.length() > 255) throw new InvalidCsvRowException("Ім'я автора довше за 255 символів");
        String description = required(row.description(), "опис", 500);
        String topic = required(row.topic(), "тема", 100);
        Year year = year(row.publishingYear());
        String language = required(row.language(), "мова", 30);
        String resourceType = required(row.resourceType(), "вид ресурсу", 100);

        ResourceTypeValidationStrategy strategy = strategies.get(resourceType);
        if (strategy == null)
            throw new InvalidCsvRowException("Невідомий вид ресурсу " + resourceType + ". Допустимі: "
                    + String.join(", ", new TreeSet<>(strategies.keySet())));
        PhysicalBook book = new PhysicalBook(name, new HashSet<>(), description, topic, year, language, resourceType);
        try {
            strategy.validateResourceType(book.getPublishingYear());
        } catch (IllegalResourceTypeException e) {
            throw new InvalidCsvRowException(e.getMessage());
        }

        if (!knownKeys.add(key(name, year, authors))) return null;
        return new ImportItem(book, authors);
    }

    private static String required(String value, String field, int maxLength) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) throw new InvalidCsvRowException("Порожнє поле " + field);
        if (trimmed.length() > maxLength)
            throw new InvalidCsvRowException("Поле " + field + " довше за " + maxLength + " символів");
        return trimmed;
    }

    private static Year year(String value) {
        String trimmed = required(value, "рік публікації", 4);
        Year year;
        try {
            year = Year.of(Integer.parseInt(trimmed));
        } catch (NumberFormatException _) {
            throw new InvalidCsvRowException("Рік публікації не є числом: " + trimmed);
        }
        if (year.isAfter(Year.now(ZoneOffset.UTC))) throw new InvalidCsvRowException("Рік публікації в майбутньому: " + year);
        return year;
    }

    static String key(String name, Year year, Collection<String> authors) {
        String authorKey = authors.stream().map(a -> a.trim().toLowerCase(Locale.ROOT)).sorted()
                .collect(Collectors.joining(String.valueOf(KEY_SEPARATOR)));
        return name.trim().toLowerCase(Locale.ROOT) + KEY_SEPARATOR + year + KEY_SEPARATOR + authorKey;
    }
}
