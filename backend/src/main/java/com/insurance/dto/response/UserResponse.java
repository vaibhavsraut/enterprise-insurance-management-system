package com.insurance.dto.response;

import com.insurance.entity.Role;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record UserResponse(
        Long id,
        String fullName,
        String email,
        Role role,
        String phone,
        LocalDate dateOfBirth,
        boolean active,
        LocalDateTime createdAt
) {
}
