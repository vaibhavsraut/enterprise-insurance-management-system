package com.insurance.mapper;

import com.insurance.dto.response.UserResponse;
import com.insurance.entity.AppUser;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {

    public UserResponse toResponse(AppUser user) {
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.getPhone(),
                user.getDateOfBirth(),
                user.isActive(),
                user.getCreatedAt());
    }
}
