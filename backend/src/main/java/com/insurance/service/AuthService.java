package com.insurance.service;

import com.insurance.dto.request.LoginRequest;
import com.insurance.dto.request.RegisterRequest;
import com.insurance.dto.response.AuthResponse;
import com.insurance.dto.response.UserResponse;
import com.insurance.entity.AppUser;
import com.insurance.entity.Role;
import com.insurance.exception.ConflictException;
import com.insurance.exception.ResourceNotFoundException;
import com.insurance.exception.UnauthorizedException;
import com.insurance.mapper.UserMapper;
import com.insurance.repository.UserRepository;
import com.insurance.security.AuthUser;
import com.insurance.security.CurrentUserProvider;
import com.insurance.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final UserMapper userMapper;
    private final AuditService auditService;
    private final CurrentUserProvider currentUserProvider;

    /** Registers a new CUSTOMER account and returns an access token. */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("An account with this email already exists");
        }

        AppUser user = new AppUser(
                request.fullName().trim(),
                email,
                passwordEncoder.encode(request.password()),
                Role.CUSTOMER,
                blankToNull(request.phone()),
                request.dateOfBirth());
        user = userRepository.save(user);

        AuthUser actor = new AuthUser(user.getId(), user.getEmail(), user.getRole());
        auditService.record(actor, "USER_REGISTERED", "USER", user.getId(), "Customer self-registration: " + email);
        log.info("Registered new customer userId={} email={}", user.getId(), email);

        return buildAuthResponse(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        AppUser user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));

        if (!user.isActive() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid email or password");
        }
        log.info("Login successful userId={} role={}", user.getId(), user.getRole());
        return buildAuthResponse(user);
    }

    @Transactional(readOnly = true)
    public UserResponse currentUser() {
        AuthUser principal = currentUserProvider.requireCurrentUser();
        AppUser user = userRepository.findById(principal.id())
                .orElseThrow(() -> new UnauthorizedException("User account no longer exists"));
        return userMapper.toResponse(user);
    }

    private AuthResponse buildAuthResponse(AppUser user) {
        String token = jwtService.generateToken(user);
        return new AuthResponse(token, jwtService.getExpirationMs(), userMapper.toResponse(user));
    }

    private static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
