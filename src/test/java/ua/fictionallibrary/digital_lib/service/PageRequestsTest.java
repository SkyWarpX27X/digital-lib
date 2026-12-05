package ua.fictionallibrary.digital_lib.service;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import ua.fictionallibrary.digital_lib.common.PageRequests;
import ua.fictionallibrary.digital_lib.exception.InvalidSortException;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PageRequestsTest {

    private static final Map<String, String> ALLOWED = Map.of("surname", "user.surname");

    @Test
    void noSort_usesDefaultPlusIdTieBreaker() {
        Pageable result = PageRequests.sorted(PageRequest.of(2, 10), Sort.by("name"), ALLOWED);

        assertThat(result.getPageNumber()).isEqualTo(2);
        assertThat(result.getPageSize()).isEqualTo(10);
        assertThat(result.getSort()).isEqualTo(Sort.by("name", "id"));
    }

    @Test
    void allowedSort_isMappedToEntityPathKeepingDirection() {
        Pageable result = PageRequests.sorted(PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "surname")),
                Sort.by("name"), ALLOWED, "ownerId");

        assertThat(result.getSort()).isEqualTo(Sort.by(Sort.Order.desc("user.surname"), Sort.Order.asc("ownerId")));
    }

    @Test
    void unknownSort_isRejected() {
        assertThatThrownBy(() -> PageRequests.sorted(PageRequest.of(0, 20, Sort.by("password")), Sort.by("name"), ALLOWED))
                .isInstanceOf(InvalidSortException.class)
                .hasMessageContaining("password");
    }

    @Test
    void loadInOrder_keepsIdOrderAndTotals() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        var ids = new PageImpl<>(List.of(a, b), PageRequest.of(1, 2), 7);

        var page = PageRequests.loadInOrder(ids, found -> List.of(b.toString(), a.toString()), UUID::fromString);

        assertThat(page.getContent()).containsExactly(a.toString(), b.toString());
        assertThat(page.getTotalElements()).isEqualTo(7);
        assertThat(page.getNumber()).isEqualTo(1);
    }
}
