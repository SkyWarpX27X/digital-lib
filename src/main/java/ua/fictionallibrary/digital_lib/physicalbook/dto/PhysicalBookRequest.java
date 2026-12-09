package ua.fictionallibrary.digital_lib.physicalbook.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.*;
import java.time.Year;
import java.util.List;


public record PhysicalBookRequest(
        @NotBlank(message = "Name must not be empty")
        @Size(max = 100, message = "Name length must be maximum 100")
        String name,
        @NotEmpty(message = "List of authors must not be empty")
        List<String> authors,
        @NotBlank(message = "Description must not be empty")
        @Size(max = 500, message = "Description length must be maximum 500")
        String description,
        @NotBlank(message = "Topic must be specified")
        @Size(max = 100, message = "Topic length must be maximum 100")
        String topic,
        @NotNull(message = "Year of publishing must be specified")
        @PastOrPresent(message = "Year of publishing can not be in future")
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy")
        Year publishingYear,
        @NotBlank(message = "Language of book must be specified")
        @Size(min = 3, max = 30, message = "Language field length must be at least 3 and maximum 30")
        String language,
        @NotBlank(message = "Type of resource must be specified")
        String resourceType
) {
        public PhysicalBookRequest {
                authors = (authors != null) ? List.copyOf(authors) : List.of();
        }
}