package io.github.yatoenough.payment_service.common.error;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/** The single error body returned by every failing endpoint. */
public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<FieldErrorDto> fieldErrors
) {

    public static ErrorResponse of(ErrorCode code, String message, String path) {
        return of(code, message, path, List.of());
    }

    public static ErrorResponse of(ErrorCode code, String message, String path, List<FieldErrorDto> fieldErrors) {
        return new ErrorResponse(Instant.now(), code.status().value(), code.name(), message, path, fieldErrors);
    }
}
