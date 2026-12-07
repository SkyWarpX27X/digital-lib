package ua.fictionallibrary.digital_lib.service;

import org.junit.jupiter.api.Test;
import ua.fictionallibrary.digital_lib.bookmark.BookmarkId;
import ua.fictionallibrary.digital_lib.favorite.FavoriteId;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CompositeIdTest {

    private final UUID user = UUID.randomUUID();
    private final UUID book = UUID.randomUUID();

    @Test
    void bookmarkId_equalityIsByUserAndBook() {
        BookmarkId id = new BookmarkId(user, book);

        assertThat(id).isEqualTo(id)
                .isEqualTo(new BookmarkId(user, book))
                .hasSameHashCodeAs(new BookmarkId(user, book))
                .isNotEqualTo(new BookmarkId(user, UUID.randomUUID()))
                .isNotEqualTo(new BookmarkId(UUID.randomUUID(), book))
                .isNotEqualTo(new FavoriteId(user, book))
                .isNotEqualTo(null);
        assertThat(new HashSet<>(List.of(id, new BookmarkId(user, book)))).hasSize(1);
    }

    @Test
    void bookmarkId_settersChangeIdentity() {
        BookmarkId id = new BookmarkId();
        id.setUser(user);
        id.setBook(book);

        assertThat(id.getUserId()).isEqualTo(user);
        assertThat(id.getBook()).isEqualTo(book);
        assertThat(id).isEqualTo(new BookmarkId(user, book));
    }

    @Test
    void favoriteId_equalityIsByUserAndBook() {
        FavoriteId id = new FavoriteId(user, book);

        assertThat(id).isEqualTo(id)
                .isEqualTo(new FavoriteId(user, book))
                .hasSameHashCodeAs(new FavoriteId(user, book))
                .isNotEqualTo(new FavoriteId(user, UUID.randomUUID()))
                .isNotEqualTo(new FavoriteId(UUID.randomUUID(), book))
                .isNotEqualTo(new BookmarkId(user, book))
                .isNotEqualTo(null);
        assertThat(new FavoriteId()).isEqualTo(new FavoriteId());
    }
}
