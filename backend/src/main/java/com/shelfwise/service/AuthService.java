package com.shelfwise.service;

import com.shelfwise.dto.LoginRequestDTO;
import com.shelfwise.dto.LoginResponseDTO;
import com.shelfwise.dto.MessageResponseDTO;
import com.shelfwise.dto.RegisterRequestDTO;
import com.shelfwise.dto.UserProfileDTO;
import com.shelfwise.model.EmailToken;
import com.shelfwise.model.EmailToken.TokenType;
import com.shelfwise.model.User;
import com.shelfwise.model.User.Role;
import com.shelfwise.repository.EmailTokenRepository;
import com.shelfwise.repository.UserRepository;
import com.shelfwise.security.JwtService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final EmailTokenRepository emailTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final EmailService emailService;

    public LoginResponseDTO login(LoginRequestDTO request) {
        String identifier = request.getIdentifier().trim();
        User user = userRepository.findByEmailOrUsername(identifier, identifier)
                .orElse(null);

        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            log.warn("Login failed for identifier '{}'", identifier);
            return LoginResponseDTO.builder()
                    .success(false)
                    .message("Invalid email/username or password")
                    .build();
        }

        if (!Boolean.TRUE.equals(user.getEmailVerified())) {
            log.warn("Login blocked for unverified user '{}'", user.getUsername());
            return LoginResponseDTO.builder()
                    .success(false)
                    .message("Email not verified. Please verify your email or request a new verification link.")
                    .build();
        }

        String token = jwtService.generateToken(user);
        log.info("User logged in successfully: {} ({})", user.getUsername(), user.getRole());

        return LoginResponseDTO.builder()
                .success(true)
                .token(token)
                .userId(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .role(user.getRole())
                .avatarUrl(user.getAvatarUrl())
                .message("Login successful")
                .build();
    }

    @Transactional
    public LoginResponseDTO register(RegisterRequestDTO request) {
        String email = request.getEmail().trim().toLowerCase();
        String username = request.getUsername().trim();

        if (userRepository.existsByEmail(email)) {
            return LoginResponseDTO.builder()
                    .success(false)
                    .message("Email is already registered")
                    .build();
        }

        if (userRepository.existsByUsername(username)) {
            return LoginResponseDTO.builder()
                    .success(false)
                    .message("Username is already taken")
                    .build();
        }

        // Security: ignore any client-supplied role; always assign STORE_MANAGER on self-registration
        User user = User.builder()
                .username(username)
                .email(email)
                .password(passwordEncoder.encode(request.getPassword()))
                .fullName(request.getFullName().trim())
                .role(Role.STORE_MANAGER)
                .emailVerified(false)
                .avatarUrl("https://api.dicebear.com/7.x/avataaars/svg?seed=" + username)
                .build();

        User saved = userRepository.save(user);
        String rawToken = createAndSaveToken(saved, TokenType.VERIFY, 24);
        emailService.sendVerificationEmail(saved.getEmail(), saved.getFullName(), rawToken);

        log.info("Registered new user (pending verification): {} ({})", saved.getUsername(), saved.getRole());

        return LoginResponseDTO.builder()
                .success(true)
                .userId(saved.getId())
                .username(saved.getUsername())
                .email(saved.getEmail())
                .fullName(saved.getFullName())
                .role(saved.getRole())
                .avatarUrl(saved.getAvatarUrl())
                .message("Registration successful. Please check your email to verify your account.")
                .build();
    }

    @Transactional
    public MessageResponseDTO verifyEmail(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return MessageResponseDTO.builder()
                    .success(false)
                    .message("Verification token is required")
                    .build();
        }

        String hash = sha256Hex(rawToken.trim());
        EmailToken emailToken = emailTokenRepository.findByTokenHashAndType(hash, TokenType.VERIFY)
                .orElse(null);

        if (emailToken == null || emailToken.getUsedAt() != null
                || emailToken.getExpiresAt().isBefore(LocalDateTime.now())) {
            return MessageResponseDTO.builder()
                    .success(false)
                    .message("Verification link is invalid or has expired")
                    .build();
        }

        emailToken.setUsedAt(LocalDateTime.now());
        emailTokenRepository.save(emailToken);

        User user = emailToken.getUser();
        user.setEmailVerified(true);
        userRepository.save(user);

        log.info("Verified email for user '{}'", user.getUsername());
        return MessageResponseDTO.builder()
                .success(true)
                .message("Email verified successfully. You can now sign in.")
                .build();
    }

    @Transactional
    public MessageResponseDTO resendVerification(String emailInput) {
        String email = emailInput.trim().toLowerCase();
        userRepository.findByEmail(email).ifPresent(user -> {
            if (!Boolean.TRUE.equals(user.getEmailVerified())) {
                String rawToken = createAndSaveToken(user, TokenType.VERIFY, 24);
                emailService.sendVerificationEmail(user.getEmail(), user.getFullName(), rawToken);
            }
        });

        return MessageResponseDTO.builder()
                .success(true)
                .message("If an unverified account exists for that email, a verification link has been sent.")
                .build();
    }

    @Transactional
    public MessageResponseDTO forgotPassword(String emailInput) {
        String email = emailInput.trim().toLowerCase();
        userRepository.findByEmail(email).ifPresent(user -> {
            String rawToken = createAndSaveToken(user, TokenType.RESET, 1);
            emailService.sendPasswordResetEmail(user.getEmail(), user.getFullName(), rawToken);
        });

        // Never reveal whether the email exists
        return MessageResponseDTO.builder()
                .success(true)
                .message("If an account exists for that email, a password reset link has been sent.")
                .build();
    }

    @Transactional
    public MessageResponseDTO resetPassword(String rawToken, String newPassword) {
        String hash = sha256Hex(rawToken.trim());
        EmailToken emailToken = emailTokenRepository.findByTokenHashAndType(hash, TokenType.RESET)
                .orElse(null);

        if (emailToken == null || emailToken.getUsedAt() != null
                || emailToken.getExpiresAt().isBefore(LocalDateTime.now())) {
            return MessageResponseDTO.builder()
                    .success(false)
                    .message("Password reset link is invalid or has expired")
                    .build();
        }

        emailToken.setUsedAt(LocalDateTime.now());
        emailTokenRepository.save(emailToken);

        User user = emailToken.getUser();
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        log.info("Password reset completed for user '{}'", user.getUsername());
        return MessageResponseDTO.builder()
                .success(true)
                .message("Password updated successfully. You can now sign in.")
                .build();
    }

    @Transactional
    public UserProfileDTO updateUserRole(Long userId, Role newRole) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found: " + userId));
        user.setRole(newRole);
        User saved = userRepository.save(user);
        log.info("Updated role for user {} to {}", saved.getUsername(), newRole);
        return UserProfileDTO.from(saved);
    }

    public UserProfileDTO getUserProfile(String identifier) {
        User user = userRepository.findByEmailOrUsername(identifier, identifier)
                .orElseThrow(() -> new RuntimeException("User not found: " + identifier));
        return UserProfileDTO.from(user);
    }

    private String createAndSaveToken(User user, TokenType type, int hoursValid) {
        byte[] randomBytes = new byte[32];
        SECURE_RANDOM.nextBytes(randomBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        EmailToken token = EmailToken.builder()
                .user(user)
                .tokenHash(sha256Hex(rawToken))
                .type(type)
                .expiresAt(LocalDateTime.now().plusHours(hoursValid))
                .build();
        emailTokenRepository.save(token);
        return rawToken;
    }

    private String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }
}
