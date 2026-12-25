package com.shelfwise.service;

import com.shelfwise.dto.LoginRequestDTO;
import com.shelfwise.dto.LoginResponseDTO;
import com.shelfwise.dto.RegisterRequestDTO;
import com.shelfwise.dto.UserProfileDTO;
import com.shelfwise.model.User;
import com.shelfwise.model.User.Role;
import com.shelfwise.repository.UserRepository;
import com.shelfwise.security.JwtService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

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
                .avatarUrl("https://api.dicebear.com/7.x/avataaars/svg?seed=" + username)
                .build();

        User saved = userRepository.save(user);
        String token = jwtService.generateToken(saved);

        log.info("Registered new user: {} ({})", saved.getUsername(), saved.getRole());

        return LoginResponseDTO.builder()
                .success(true)
                .token(token)
                .userId(saved.getId())
                .username(saved.getUsername())
                .email(saved.getEmail())
                .fullName(saved.getFullName())
                .role(saved.getRole())
                .avatarUrl(saved.getAvatarUrl())
                .message("Registration successful")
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
}
