package ua.fictionallibrary.digital_lib.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import ua.fictionallibrary.digital_lib.bookmark.*;
import ua.fictionallibrary.digital_lib.bookmark.implementation.BookmarkServiceImpl;
import ua.fictionallibrary.digital_lib.bookmark.dto.BookmarkRequest;
import ua.fictionallibrary.digital_lib.bookmark.dto.BookmarkResponse;
import ua.fictionallibrary.digital_lib.starter.exception.DataNotFoundException;
import ua.fictionallibrary.digital_lib.starter.exception.DuplicateException;

import ua.fictionallibrary.digital_lib.digitizedbook.DigitizedBookService;
import ua.fictionallibrary.digital_lib.digitizedbook.dto.DigitizedBookResponse;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookmarkServiceImplTest {
    @Mock
    BookmarkRepository repository;
    @Mock
    ApplicationEventPublisher eventPublisher;
    @Mock
    DigitizedBookService digitizedBookService;
    BookmarkService service;

    @BeforeEach
    void setUp() {
        service = new BookmarkServiceImpl(repository, eventPublisher, digitizedBookService);
    }

    @Test
    void getUserBookmarks_addsBookNamesAndSkipsDeletedBooks() {
        UUID userId = UUID.randomUUID();
        Bookmark kept = new Bookmark(userId, UUID.randomUUID(), 5);
        Bookmark orphan = new Bookmark(userId, UUID.randomUUID(), 9);
        when(repository.findByUserId(userId)).thenReturn(List.of(kept, orphan));
        DigitizedBookResponse book = new DigitizedBookResponse(kept.getBookId(), "Кобзар", List.of(), null, null,
                null, null, null, false, null, null, true);
        when(digitizedBookService.getDigitizedBooks(List.of(kept.getBookId(), orphan.getBookId()), null))
                .thenReturn(List.of(book));

        List<BookmarkResponse> result = service.getUserBookmarks(userId);

        assertThat(result).isEqualTo(List.of(new BookmarkResponse(userId, kept.getBookId(), 5, "Кобзар")));
    }

    private Bookmark entity() {
        return new Bookmark(UUID.randomUUID(), UUID.randomUUID(), 42);
    }

    private static BookmarkRequest request(Bookmark bookmark) {
        return new BookmarkRequest(bookmark.getBookId(), bookmark.getPageNumber());
    }

    private BookmarkId toId(UUID userId, UUID bookId) {
        return new BookmarkId(userId, bookId);
    }

    @Test
    void addBookmark_successfullyAddsAndPublishesEvent() {
        Bookmark bookmark = entity();
        when(repository.existsById(toId(bookmark.getUserId(), bookmark.getBookId()))).thenReturn(false);
        when(repository.save(any(Bookmark.class))).thenAnswer(inv -> inv.getArgument(0));

        BookmarkResponse response = service.addBookmark(bookmark.getUserId(), request(bookmark));

        assertThat(response).isNotNull();
        assertThat(response.userId()).isEqualTo(bookmark.getUserId());
        assertThat(response.bookId()).isEqualTo(bookmark.getBookId());
        assertThat(response.pageNumber()).isEqualTo(bookmark.getPageNumber());

        verify(repository).save(any(Bookmark.class));

        ArgumentCaptor<BookmarkAddedEvent> eventCaptor = ArgumentCaptor.forClass(BookmarkAddedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().userId()).isEqualTo(bookmark.getUserId());
        assertThat(eventCaptor.getValue().bookId()).isEqualTo(bookmark.getBookId());
        assertThat(eventCaptor.getValue().pageNumber()).isEqualTo(bookmark.getPageNumber());
    }

    @Test
    void addBookmark_throwsOnDuplicate() {
        Bookmark bookmark = entity();
        when(repository.existsById(toId(bookmark.getUserId(), bookmark.getBookId()))).thenReturn(true);

        assertThatExceptionOfType(DuplicateException.class)
                .isThrownBy(() -> service.addBookmark(bookmark.getUserId(), request(bookmark)));
        verify(repository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void getBookmark_returnsCorrectDTO() {
        Bookmark bookmark = entity();
        when(repository.findById(toId(bookmark.getUserId(), bookmark.getBookId()))).thenReturn(Optional.of(bookmark));

        BookmarkResponse response = service.getBookmark(bookmark.getUserId(), bookmark.getBookId());

        assertThat(response).isNotNull();
        assertThat(response.userId()).isEqualTo(bookmark.getUserId());
        assertThat(response.bookId()).isEqualTo(bookmark.getBookId());
        assertThat(response.pageNumber()).isEqualTo(bookmark.getPageNumber());

        verify(repository).findById(toId(bookmark.getUserId(), bookmark.getBookId()));
    }

    @Test
    void getBookmark_throwsOnUnknownBookmark() {
        UUID userId = UUID.randomUUID();
        UUID bookId = UUID.randomUUID();
        when(repository.findById(toId(userId, bookId))).thenReturn(Optional.empty());

        assertThatExceptionOfType(DataNotFoundException.class).isThrownBy(() -> service.getBookmark(userId, bookId));

        verify(repository).findById(toId(userId, bookId));
    }

    @Test
    void deleteBookmark_successfullyDeletesBookmark() {
        UUID userId = UUID.randomUUID();
        UUID bookId = UUID.randomUUID();
        when(repository.existsById(toId(userId, bookId))).thenReturn(true);

        service.deleteBookmark(userId, bookId);

        verify(repository).existsById(toId(userId, bookId));
        verify(repository).deleteById(toId(userId, bookId));
    }

    @Test
    void deleteBookmark_throwsOnUnknownBookmark() {
        UUID userId = UUID.randomUUID();
        UUID bookId = UUID.randomUUID();
        when(repository.existsById(toId(userId, bookId))).thenReturn(false);

        assertThatExceptionOfType(DataNotFoundException.class).isThrownBy(() -> service.deleteBookmark(userId, bookId));

        verify(repository, never()).deleteById(any());
    }

    @Test
    void updatePageNumber_throwsOnUnknownBookmark() {
        UUID userId = UUID.randomUUID();
        UUID bookId = UUID.randomUUID();
        UpdatePageNumberCommand command = new UpdatePageNumberCommand(120);
        when(repository.findById(toId(userId, bookId))).thenReturn(Optional.empty());

        assertThatExceptionOfType(DataNotFoundException.class)
                .isThrownBy(() -> service.updatePageNumber(userId, bookId, command));

        verify(repository, never()).save(any());
    }


}
