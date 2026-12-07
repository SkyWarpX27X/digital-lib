package ua.fictionallibrary.digital_lib.common;

import org.springframework.batch.infrastructure.item.file.FlatFileItemReader;
import org.springframework.batch.infrastructure.item.file.LineMapper;
import org.springframework.batch.infrastructure.item.file.builder.FlatFileItemReaderBuilder;
import org.springframework.batch.infrastructure.item.file.separator.DefaultRecordSeparatorPolicy;
import org.springframework.batch.infrastructure.item.file.transform.DelimitedLineTokenizer;
import org.springframework.batch.infrastructure.item.file.transform.LineAggregator;
import org.springframework.core.io.Resource;

import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class Csv {
    public static final String DELIMITER = ";";
    public static final char QUOTE = '"';
    public static final String BOM = "\uFEFF";
    public static final String MULTI_VALUE_SEPARATOR = "|";

    private Csv() {}

    public static DelimitedLineTokenizer tokenizer(String... names) {
        DelimitedLineTokenizer tokenizer = new DelimitedLineTokenizer(DELIMITER);
        tokenizer.setQuoteCharacter(QUOTE);
        tokenizer.setNames(names);
        return tokenizer;
    }

    public static <T> FlatFileItemReader<T> reader(String name, Resource resource, LineMapper<T> lineMapper) {
        return new FlatFileItemReaderBuilder<T>()
                .name(name)
                .resource(resource)
                .encoding("UTF-8")
                .linesToSkip(1)
                .recordSeparatorPolicy(new DefaultRecordSeparatorPolicy())
                .lineMapper(lineMapper)
                .build();
    }

    public static <T> LineAggregator<T> aggregator(Function<T, List<?>> fields) {
        return item -> line(fields.apply(item));
    }

    public static String line(List<?> fields) {
        return fields.stream().map(Csv::quote).collect(Collectors.joining(DELIMITER));
    }

    static String quote(Object value) {
        String s = value == null ? "" : value.toString();
        if (s.contains(DELIMITER) || s.indexOf(QUOTE) >= 0 || s.contains("\n") || s.contains("\r"))
            return QUOTE + s.replace("\"", "\"\"") + QUOTE;
        return s;
    }
}
