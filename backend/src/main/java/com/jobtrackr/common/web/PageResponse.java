package com.jobtrackr.common.web;

import java.util.List;
import org.springframework.data.domain.Page;

/** Stable pagination envelope; we don't serialize Spring's Page directly because its JSON shape is not a contract. */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
