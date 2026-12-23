package com.insurance.security;

import com.insurance.exception.UnauthorizedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Gives services access to the authenticated caller. */
@Component
public class CurrentUserProvider {

    public AuthUser requireCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthUser user)) {
            throw new UnauthorizedException("Authentication is required");
        }
        return user;
    }
}
