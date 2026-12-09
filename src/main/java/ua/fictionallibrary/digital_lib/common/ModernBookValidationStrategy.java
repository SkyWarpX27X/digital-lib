package ua.fictionallibrary.digital_lib.common;

import org.springframework.stereotype.Component;
import ua.fictionallibrary.digital_lib.exception.IllegalResourceTypeException;

import java.time.Year;

@Component
public class ModernBookValidationStrategy implements ResourceTypeValidationStrategy {
    @Override
    public String getResourceType() {
        return "Книга";
    }

    @Override
    public void validateResourceType(Year publishingYear) {
        if (publishingYear.isBefore(Year.of(1830)) || publishingYear.equals(Year.of(1830)))
            throw new IllegalResourceTypeException("Книги видані раніше за 1830 можуть бути лише стародруками");
    }
}