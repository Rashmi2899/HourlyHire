package com.hourlyhire.shared.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        boolean success,
        String message,
        T data,
        PaginationMetadata pagination,
        Instant timestamp,
        String path) {

    public static <T> ApiResponse<T> ok(String message, T data, String path) {
        return new ApiResponse<>(true, message, data, null, Instant.now(), path);
    }

    public static <T> ApiResponse<List<T>> page(String message, Page<T> page, String path) {
        return new ApiResponse<>(true, message, page.getContent(),
                PaginationMetadata.from(page), Instant.now(), path);
    }
}