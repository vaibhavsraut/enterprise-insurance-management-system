package com.insurance.dto;

import java.time.LocalDateTime;
import java.util.Map;

/** Standard error body returned by the API and by the security handlers. */
public record ApiError(
        LocalDateTime timestamp,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> fieldErrors
) {
}
