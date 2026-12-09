package ua.fictionallibrary.digital_lib.common;

import org.springframework.stereotype.Component;
import ua.fictionallibrary.digital_lib.exception.IllegalResourceTypeException;

import java.time.Year;

@Component
public class OldBookValidationStrategy implements ResourceTypeValidationStrategy {
    @Override
    public String getResourceType() {
        return "Стародрук";
    }

    @Override
    public void validateResourceType(Year publishingYear) {
        if (publishingYear.isAfter(Year.of(1830)))
            throw new IllegalResourceTypeException("Книги видані пізніше за 1830 не можуть бути стародруками");
    }
}