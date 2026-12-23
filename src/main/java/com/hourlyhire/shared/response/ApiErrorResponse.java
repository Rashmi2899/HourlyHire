package com.hourlyhire.shared.response;

import com.hourlyhire.shared.observability.CorrelationIdFilter;
import java.time.Instant;
import java.util.List;
import org.slf4j.MDC;

public record ApiErrorResponse(
        boolean success,
        ApiError error,
        Instant timestamp,
        String path,
        String correlationId) {

    public record ApiError(String code, String message, List<FieldErrorDetail> details) {
    }

    public static ApiErrorResponse of(String code, String message,
                                      List<FieldErrorDetail> details, String path) {
        return new ApiErrorResponse(
                false,
                new ApiError(code, message, details),
                Instant.now(),
                path,
                MDC.get(CorrelationIdFilter.MDC_KEY));
    }
}