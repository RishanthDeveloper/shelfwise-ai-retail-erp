package com.shelfwise.security;

import com.shelfwise.model.User;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    private static final String VALID_SECRET = "test-secret-key-must-be-at-least-32-bytes-long!";

    @Test
    void generateAndParseToken_succeeds() {
        JwtService jwtService = new JwtService(VALID_SECRET, 3600_000L);
        jwtService.init();

        User user = User.builder()
                .id(42L)
                .username("manager")
                .email("manager@shelfwise.ai")
                .role(User.Role.STORE_MANAGER)
                .build();

        String token = jwtService.generateToken(user);
        assertNotNull(token);
        assertTrue(jwtService.isTokenValid(token));
        assertEquals("manager", jwtService.extractUsername(token));
        assertEquals("STORE_MANAGER", jwtService.extractRole(token));
    }

    @Test
    void tamperedToken_isRejected() {
        JwtService jwtService = new JwtService(VALID_SECRET, 3600_000L);
        jwtService.init();

        User user = User.builder()
                .id(1L)
                .username("admin")
                .email("admin@shelfwise.ai")
                .role(User.Role.ADMIN)
                .build();

        String token = jwtService.generateToken(user);
        String tampered = token.substring(0, token.length() - 4) + "xxxx";
        assertFalse(jwtService.isTokenValid(tampered));
    }

    @Test
    void shortSecret_throwsAtInit() {
        JwtService jwtService = new JwtService("too-short-secret", 3600_000L);
        assertThrows(IllegalStateException.class, jwtService::init);
    }
}
