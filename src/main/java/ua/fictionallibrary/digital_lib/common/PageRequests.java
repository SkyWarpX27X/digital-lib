package ua.fictionallibrary.digital_lib.common;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import ua.fictionallibrary.digital_lib.exception.InvalidSortException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class PageRequests {
    private PageRequests() {
    }

    public static Pageable sorted(Pageable pageable, Sort defaultSort, Map<String, String> allowed) {
        return sorted(pageable, defaultSort, allowed, "id");
    }

    public static Pageable sorted(Pageable pageable, Sort defaultSort, Map<String, String> allowed, String idProperty) {
        Sort sort = defaultSort;
        if (pageable.getSort().isSorted()) {
            List<Sort.Order> orders = new ArrayList<>();
            for (Sort.Order order : pageable.getSort()) {
                String path = allowed.get(order.getProperty());
                if (path == null)
                    throw new InvalidSortException("Сортування за полем " + order.getProperty()
                            + " не підтримується. Дозволено: " + String.join(", ", allowed.keySet()));
                orders.add(order.withProperty(path));
            }
            sort = Sort.by(orders);
        }
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort.and(Sort.by(idProperty)));
    }

    public static <T> Page<T> loadInOrder(Page<UUID> ids, Function<List<UUID>, List<T>> loader, Function<T, UUID> idOf) {
        Map<UUID, T> byId = loader.apply(ids.getContent()).stream().collect(Collectors.toMap(idOf, Function.identity()));
        List<T> ordered = ids.getContent().stream().map(byId::get).filter(Objects::nonNull).toList();
        return new PageImpl<>(ordered, ids.getPageable(), ids.getTotalElements());
    }
}
