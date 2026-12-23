package com.insurance.security;

import com.insurance.entity.Role;

/** Principal stored in the SecurityContext after a JWT is verified. */
public record AuthUser(Long id, String email, Role role) {

    public boolean isStaff() {
        return role == Role.ADMIN || role == Role.AGENT;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
