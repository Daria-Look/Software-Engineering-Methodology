package ru.casebook.dims.api;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.util.List;

public record PageResult<T>(List<T> items, int page, int size, long total) {
    public static <T> PageResult<T> from(Page<T> result) {
        return new PageResult<>(result.getContent(), result.getNumber(), result.getSize(), result.getTotalElements());
    }

    public static PageRequest request(int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw ApiException.invalid("Проверьте номер и размер страницы");
        }
        return PageRequest.of(page, size);
    }
}
