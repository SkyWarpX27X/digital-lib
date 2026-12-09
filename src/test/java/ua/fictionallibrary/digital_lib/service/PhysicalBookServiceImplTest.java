package ua.fictionallibrary.digital_lib.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import ua.fictionallibrary.digital_lib.author.Author;
import ua.fictionallibrary.digital_lib.author.AuthorService;
import ua.fictionallibrary.digital_lib.physicalbook.PhysicalBookAddedEvent;
import ua.fictionallibrary.digital_lib.physicalbook.dto.PhysicalBookRequest;
import ua.fictionallibrary.digital_lib.physicalbook.implementations.ModernBookValidationStrategy;
import ua.fictionallibrary.digital_lib.physicalbook.implementations.OldBookValidationStrategy;
import ua.fictionallibrary.digital_lib.physicalbook.ResourceTypeValidationStrategy;
import ua.fictionallibrary.digital_lib.starter.exception.DataNotFoundException;
import ua.fictionallibrary.digital_lib.exception.IllegalResourceTypeException;
import ua.fictionallibrary.digital_lib.physicalbook.PhysicalBook;
import ua.fictionallibrary.digital_lib.physicalbook.dto.PhysicalBookResponse;
import ua.fictionallibrary.digital_lib.physicalbook.PhysicalBookRepository;
import ua.fictionallibrary.digital_lib.physicalbook.implementations.PhysicalBookServiceImpl;

import java.time.Year;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PhysicalBookServiceImplTest {
    @Mock
    PhysicalBookRepository repository;
    @Mock
    ApplicationEventPublisher eventPublisher;
    @Mock
    AuthorService authorService;
    PhysicalBookServiceImpl service;

    @BeforeEach
    void setUp() {
        List<ResourceTypeValidationStrategy> strategies = List.of(
                new OldBookValidationStrategy(),
                new ModernBookValidationStrategy()
        );
        service = new PhysicalBookServiceImpl(repository, strategies, eventPublisher, authorService);
    }

    private PhysicalBookRequest request(Year year) {
        return new PhysicalBookRequest("Idea medicinae philosophicae", List.of("Petro Severino"),
                "description", "Історія медицини", year, "lat", "Стародрук");
    }

    private PhysicalBook entity() {
        return new PhysicalBook("Idea medicinae philosophicae", Set.of(new Author("Petro Severino")),
                "description", "Історія медицини", Year.of(1660), "lat", "Стародрук");
    }

    @Test
    void addPhysicalBook_validRequest_savesBook() {
        PhysicalBook book = entity();
        UUID bookId = book.getId();
        when(authorService.findOrCreate(any())).thenReturn(Set.of(new Author("Petro Severino")));
        when(repository.save(any(PhysicalBook.class))).thenAnswer(i -> i.getArgument(0));

        PhysicalBookResponse response = service.addPhysicalBook(request(Year.of(1660)));
        assertThat(response).isNotNull();
        assertThat(response.id()).isEqualTo(bookId);
        assertThat(response.name()).isEqualTo("Idea medicinae philosophicae");
        assertThat(response.authors()).isEqualTo(List.of("Petro Severino"));
        assertThat(response.description()).isEqualTo("description");
        assertThat(response.topic()).isEqualTo("Історія медицини");
        assertThat(response.publishingYear()).isEqualTo(Year.of(1660));
        assertThat(response.language()).isEqualTo("lat");
        assertThat(response.resourceType()).isEqualTo("Стародрук");

        verify(repository).save(any(PhysicalBook.class));
        ArgumentCaptor<PhysicalBookAddedEvent> eventCaptor = ArgumentCaptor.forClass(PhysicalBookAddedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().id()).isEqualTo(bookId);
    }

    @Test
    void addPhysicalBook_invalidResourceType_throws() {
        when(authorService.findOrCreate(any())).thenReturn(Set.of(new Author("Petro Severino")));

        assertThatExceptionOfType(IllegalResourceTypeException.class)
                .isThrownBy(() -> service.addPhysicalBook(request(Year.of(2013))));
        verify(repository, never()).save(any());
    }

    @Test
    void getPhysicalBook_existing_returnsIt() {
        PhysicalBook book = entity();
        UUID bookId = book.getId();
        when(repository.findById(bookId)).thenReturn(Optional.of(book));

        PhysicalBookResponse response = service.getPhysicalBook(bookId);
        assertThat(response).isNotNull();
        assertThat(response.name()).isEqualTo("Idea medicinae philosophicae");
        assertThat(response.authors()).isEqualTo(List.of("Petro Severino"));
        assertThat(response.description()).isEqualTo("description");
        assertThat(response.topic()).isEqualTo("Історія медицини");
        assertThat(response.publishingYear()).isEqualTo(Year.of(1660));
        assertThat(response.language()).isEqualTo("lat");
        assertThat(response.resourceType()).isEqualTo("Стародрук");

        verify(repository).findById(bookId);
    }

    @Test
    void getPhysicalBook_unknown_throwsNotFound() {
        when(repository.findById(any())).thenReturn(Optional.empty());

        assertThatExceptionOfType(DataNotFoundException.class)
                .isThrownBy(() -> service.getPhysicalBook(UUID.randomUUID()));

        verify(repository).findById(any());
    }
}