package com.hourlyhire.shared.response;

import org.springframework.data.domain.Page;

public record PaginationMetadata(
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext,
        boolean hasPrevious) {

    public static PaginationMetadata from(Page<?> p) {
        return new PaginationMetadata(
                p.getNumber(),
                p.getSize(),
                p.getTotalElements(),
                p.getTotalPages(),
                p.hasNext(),
                p.hasPrevious());
    }
}