package com.hourlyhire.shared.response;

import com.hourlyhire.shared.exception.BusinessException;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;

/** Builds a safe Pageable. Sort format: "field,asc" or "field,desc". */
public final class PageRequests {
    private static final int MAX_SIZE = 100;

    private PageRequests() {
    }

    public static Pageable of(int page, int size, String sort, Set<String> allowedFields) {
        if (page < 0 || size < 1 || size > MAX_SIZE) {
            throw invalid("page must be 0 or more and size must be between 1 and " + MAX_SIZE + ".");
        }
        String[] parts = sort.split(",", 2);
        if (!allowedFields.contains(parts[0])) {
            throw invalid("Sorting by this field is not supported.");
        }
        Sort.Direction direction = parts.length == 2
                ? Sort.Direction.fromOptionalString(parts[1])
                .orElseThrow(() -> invalid("Sort direction must be asc or desc."))
                : Sort.Direction.ASC;
        return PageRequest.of(page, size, Sort.by(direction, parts[0]));
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message);
    }
}