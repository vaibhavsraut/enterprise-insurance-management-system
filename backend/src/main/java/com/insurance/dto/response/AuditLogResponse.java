package com.insurance.dto.response;

import java.time.LocalDateTime;

public record AuditLogResponse(
        Long id,
        Long actorId,
        String actorName,
        String actorEmail,
        String action,
        String entityType,
        Long entityId,
        String details,
        LocalDateTime createdAt
) {
}
