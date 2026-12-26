package com.shelfwise.service;

import com.shelfwise.dto.LoginRequestDTO;
import com.shelfwise.dto.LoginResponseDTO;
import com.shelfwise.dto.MessageResponseDTO;
import com.shelfwise.dto.RegisterRequestDTO;
import com.shelfwise.model.EmailToken;
import com.shelfwise.model.EmailToken.TokenType;
import com.shelfwise.model.User;
import com.shelfwise.model.User.Role;
import com.shelfwise.repository.EmailTokenRepository;
import com.shelfwise.repository.UserRepository;
import com.shelfwise.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private EmailTokenRepository emailTokenRepository;
    @Mock
    private EmailService emailService;

    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        jwtService = new JwtService("unit-test-secret-key-at-least-32-bytes-long!", 3600_000L);
        jwtService.init();
        authService = new AuthService(userRepository, emailTokenRepository, passwordEncoder, jwtService, emailService);
    }

    @Test
    void register_ignoresRequestedAdminRoleAndSendsVerification() {
        RegisterRequestDTO req = RegisterRequestDTO.builder()
                .username("newuser")
                .email("NewUser@ShelfWise.ai")
                .password("secret123")
                .fullName("New User")
                .role(Role.ADMIN)
                .build();

        when(userRepository.existsByEmail("newuser@shelfwise.ai")).thenReturn(false);
        when(userRepository.existsByUsername("newuser")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(10L);
            return u;
        });

        LoginResponseDTO res = authService.register(req);

        assertTrue(res.isSuccess());
        assertNull(res.getToken());
        assertEquals(Role.STORE_MANAGER, res.getRole());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertEquals(Role.STORE_MANAGER, userCaptor.getValue().getRole());
        assertFalse(userCaptor.getValue().getEmailVerified());
        assertTrue(passwordEncoder.matches("secret123", userCaptor.getValue().getPassword()));

        verify(emailTokenRepository).save(any(EmailToken.class));
        verify(emailService).sendVerificationEmail(eq("newuser@shelfwise.ai"), eq("New User"), anyString());
    }

    @Test
    void login_blocksUnverifiedUser_andSucceedsForVerifiedUser() {
        User unverified = User.builder()
                .id(1L)
                .username("bob")
                .email("bob@shelfwise.ai")
                .password(passwordEncoder.encode("pass123"))
                .fullName("Bob")
                .role(Role.STORE_MANAGER)
                .emailVerified(false)
                .build();

        when(userRepository.findByEmailOrUsername("bob", "bob")).thenReturn(Optional.of(unverified));
        LoginResponseDTO blocked = authService.login(new LoginRequestDTO("bob", "pass123"));
        assertFalse(blocked.isSuccess());
        assertTrue(blocked.getMessage().toLowerCase().contains("not verified"));

        unverified.setEmailVerified(true);
        LoginResponseDTO ok = authService.login(new LoginRequestDTO("bob", "pass123"));
        assertTrue(ok.isSuccess());
        assertNotNull(ok.getToken());
        assertEquals("bob", jwtService.extractUsername(ok.getToken()));
    }

    @Test
    void verifyEmail_marksUserVerifiedAndTokenUsed() {
        User user = User.builder().id(2L).username("alice").emailVerified(false).build();
        EmailToken token = EmailToken.builder()
                .id(1L)
                .user(user)
                .tokenHash("ignored-in-mock")
                .type(TokenType.VERIFY)
                .expiresAt(LocalDateTime.now().plusHours(2))
                .build();

        when(emailTokenRepository.findByTokenHashAndType(anyString(), eq(TokenType.VERIFY)))
                .thenReturn(Optional.of(token));

        MessageResponseDTO res = authService.verifyEmail("raw-token-value");
        assertTrue(res.isSuccess());
        assertTrue(user.getEmailVerified());
        assertNotNull(token.getUsedAt());
    }
}
