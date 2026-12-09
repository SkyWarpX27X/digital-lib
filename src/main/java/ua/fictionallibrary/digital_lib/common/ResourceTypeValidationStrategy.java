package ua.fictionallibrary.digital_lib.common;

import java.time.Year;

public interface ResourceTypeValidationStrategy {
    String getResourceType();
    void validateResourceType(Year publishingYear);
}
