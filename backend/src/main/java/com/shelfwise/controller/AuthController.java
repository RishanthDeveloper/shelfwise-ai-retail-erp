package com.shelfwise.controller;

import com.shelfwise.dto.EmailRequestDTO;
import com.shelfwise.dto.LoginRequestDTO;
import com.shelfwise.dto.LoginResponseDTO;
import com.shelfwise.dto.MessageResponseDTO;
import com.shelfwise.dto.RegisterRequestDTO;
import com.shelfwise.dto.ResetPasswordRequestDTO;
import com.shelfwise.dto.RoleUpdateRequestDTO;
import com.shelfwise.dto.UserProfileDTO;
import com.shelfwise.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "User login, registration, email verification, and identity endpoints")
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    @Operation(summary = "Authenticate user credentials and receive JWT access token")
    public ResponseEntity<LoginResponseDTO> login(@Valid @RequestBody LoginRequestDTO request) {
        LoginResponseDTO response = authService.login(request);
        if (!response.isSuccess()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping("/register")
    @Operation(summary = "Register a new user account (assigned STORE_MANAGER role, requires email verification)")
    public ResponseEntity<LoginResponseDTO> register(@Valid @RequestBody RegisterRequestDTO request) {
        LoginResponseDTO response = authService.register(request);
        if (!response.isSuccess()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/verify")
    @Operation(summary = "Verify user email address using verification token")
    public ResponseEntity<MessageResponseDTO> verifyEmail(@RequestParam String token) {
        MessageResponseDTO response = authService.verifyEmail(token);
        if (!response.isSuccess()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping("/resend-verification")
    @Operation(summary = "Resend email verification link")
    public ResponseEntity<MessageResponseDTO> resendVerification(@Valid @RequestBody EmailRequestDTO request) {
        return ResponseEntity.ok(authService.resendVerification(request.getEmail()));
    }

    @PostMapping("/forgot-password")
    @Operation(summary = "Request a password reset link")
    public ResponseEntity<MessageResponseDTO> forgotPassword(@Valid @RequestBody EmailRequestDTO request) {
        return ResponseEntity.ok(authService.forgotPassword(request.getEmail()));
    }

    @PostMapping("/reset-password")
    @Operation(summary = "Reset password using a valid reset token")
    public ResponseEntity<MessageResponseDTO> resetPassword(@Valid @RequestBody ResetPasswordRequestDTO request) {
        MessageResponseDTO response = authService.resetPassword(request.getToken(), request.getNewPassword());
        if (!response.isSuccess()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }
        return ResponseEntity.ok(response);
    }

    @GetMapping("/me")
    @Operation(summary = "Fetch authenticated user profile details")
    public ResponseEntity<UserProfileDTO> getProfile(
            @RequestParam(required = false) String identifier,
            Authentication authentication) {
        String lookup = (identifier != null && !identifier.isBlank())
                ? identifier
                : authentication.getName();
        return ResponseEntity.ok(authService.getUserProfile(lookup));
    }

    @PatchMapping("/users/{id}/role")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update a user's role (ADMIN only)")
    public ResponseEntity<UserProfileDTO> updateRole(
            @PathVariable Long id,
            @Valid @RequestBody RoleUpdateRequestDTO request) {
        return ResponseEntity.ok(authService.updateUserRole(id, request.getRole()));
    }
}
