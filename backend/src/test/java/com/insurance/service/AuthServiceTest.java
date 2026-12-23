package com.insurance.service;

import com.insurance.config.AppProperties;
import com.insurance.dto.request.LoginRequest;
import com.insurance.dto.request.RegisterRequest;
import com.insurance.dto.response.AuthResponse;
import com.insurance.entity.AppUser;
import com.insurance.entity.Role;
import com.insurance.exception.ConflictException;
import com.insurance.exception.UnauthorizedException;
import com.insurance.mapper.UserMapper;
import com.insurance.repository.UserRepository;
import com.insurance.security.AuthUser;
import com.insurance.security.CurrentUserProvider;
import com.insurance.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private AuditService auditService;
    @Mock
    private CurrentUserProvider currentUserProvider;
    @Mock
    private JwtService jwtService;

    private PasswordEncoder passwordEncoder;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(4);
        authService = new AuthService(userRepository, passwordEncoder, jwtService, new UserMapper(), auditService, currentUserProvider);
    }

    private static AppUser user(String email, String rawPassword, PasswordEncoder encoder, boolean active) {
        AppUser user = new AppUser("Rohan Customer", email, encoder.encode(rawPassword), Role.CUSTOMER, "+91-9000000003", LocalDate.of(1994, 3, 10));
        user.setId(3L);
        user.setActive(active);
        user.setCreatedAt(LocalDateTime.now());
        return user;
    }

    @Test
    void registerHashesPasswordAndReturnsToken() {
        when(userRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        when(userRepository.save(any(AppUser.class))).thenAnswer(inv -> {
            AppUser saved = inv.getArgument(0);
            saved.setId(9L);
            saved.setCreatedAt(LocalDateTime.now());
            return saved;
        });
        when(jwtService.generateToken(any(AppUser.class))).thenReturn("jwt-token");
        when(jwtService.getExpirationMs()).thenReturn(3_600_000L);

        RegisterRequest request = new RegisterRequest("  Asha Rao ", "New@Example.com", "Secret123", "+91-9876543210", LocalDate.of(1995, 6, 1));
        AuthResponse response = authService.register(request);

        ArgumentCaptor<AppUser> captor = ArgumentCaptor.forClass(AppUser.class);
        verify(userRepository).save(captor.capture());
        AppUser saved = captor.getValue();
        assertEquals("Asha Rao", saved.getFullName());
        assertEquals("new@example.com", saved.getEmail(), "email is normalised to lower case");
        assertEquals(Role.CUSTOMER, saved.getRole());
        assertTrue(saved.isActive());
        assertNotNull(saved.getPasswordHash());
        assertTrue(saved.getPasswordHash().startsWith("$2"), "password must be BCrypt hashed");
        assertTrue(passwordEncoder.matches("Secret123", saved.getPasswordHash()));
        assertEquals("jwt-token", response.accessToken());
        assertEquals("Bearer", response.tokenType());
        assertEquals(Role.CUSTOMER, response.user().role());
        verify(auditService).record(any(AuthUser.class), eq("USER_REGISTERED"), eq("USER"), eq(9L), anyString());
    }

    @Test
    void registerRejectsDuplicateEmailCaseInsensitively() {
        when(userRepository.existsByEmailIgnoreCase("customer@insurance.local")).thenReturn(true);

        RegisterRequest request = new RegisterRequest("Copy Cat", "CUSTOMER@insurance.local", "Secret123", null, null);
        ConflictException ex = assertThrows(ConflictException.class, () -> authService.register(request));

        assertEquals("An account with this email already exists", ex.getMessage());
        verify(userRepository, never()).save(any());
        verify(auditService, never()).record(any(), anyString(), anyString(), any(), anyString());
    }

    @Test
    void loginReturnsTokenForValidCredentials() {
        AppUser stored = user("customer@insurance.local", "Customer@123", passwordEncoder, true);
        when(userRepository.findByEmailIgnoreCase("customer@insurance.local")).thenReturn(Optional.of(stored));
        when(jwtService.generateToken(stored)).thenReturn("jwt-token");
        when(jwtService.getExpirationMs()).thenReturn(3_600_000L);

        AuthResponse response = authService.login(new LoginRequest(" Customer@Insurance.Local ", "Customer@123"));

        assertEquals("jwt-token", response.accessToken());
        assertEquals(3_600_000L, response.expiresInMs());
        assertEquals("customer@insurance.local", response.user().email());
    }

    @Test
    void loginRejectsWrongPasswordWithGenericMessage() {
        AppUser stored = user("customer@insurance.local", "Customer@123", passwordEncoder, true);
        when(userRepository.findByEmailIgnoreCase("customer@insurance.local")).thenReturn(Optional.of(stored));

        UnauthorizedException ex = assertThrows(UnauthorizedException.class,
                () -> authService.login(new LoginRequest("customer@insurance.local", "WrongPass1")));

        assertEquals("Invalid email or password", ex.getMessage());
    }

    @Test
    void loginRejectsUnknownEmailWithSameGenericMessage() {
        when(userRepository.findByEmailIgnoreCase("nobody@example.com")).thenReturn(Optional.empty());

        UnauthorizedException ex = assertThrows(UnauthorizedException.class,
                () -> authService.login(new LoginRequest("nobody@example.com", "Customer@123")));

        assertEquals("Invalid email or password", ex.getMessage());
    }

    @Test
    void loginRejectsInactiveAccount() {
        AppUser stored = user("customer@insurance.local", "Customer@123", passwordEncoder, false);
        when(userRepository.findByEmailIgnoreCase("customer@insurance.local")).thenReturn(Optional.of(stored));

        UnauthorizedException ex = assertThrows(UnauthorizedException.class,
                () -> authService.login(new LoginRequest("customer@insurance.local", "Customer@123")));

        assertEquals("Invalid email or password", ex.getMessage());
    }

    @Test
    void currentUserReturnsProfileOfAuthenticatedUser() {
        AppUser stored = user("customer@insurance.local", "Customer@123", passwordEncoder, true);
        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthUser(3L, "customer@insurance.local", Role.CUSTOMER));
        when(userRepository.findById(3L)).thenReturn(Optional.of(stored));

        assertEquals("Rohan Customer", authService.currentUser().fullName());
    }
}
