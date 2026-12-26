package com.shelfwise.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class SecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void protectedEndpoint_returns401WithoutToken() throws Exception {
        mockMvc.perform(get("/api/products"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void actuatorHealth_isPublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }

    @Test
    void register_cannotEscalateRoleToAdmin() throws Exception {
        String body = """
                {
                  "username": "escalatetest",
                  "email": "escalate@shelfwise.ai",
                  "password": "password123",
                  "fullName": "Escalate Test",
                  "role": "ADMIN"
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(json.get("success").asBoolean());
        assertEquals("STORE_MANAGER", json.get("role").asText());
    }

    @Test
    void demoLogin_andRoleEndpointAuthorization() throws Exception {
        // Seeded manager login succeeds and can read products
        String managerLogin = """
                {"identifier":"manager@shelfwise.ai","password":"manager123"}
                """;
        MvcResult mgrRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(managerLogin))
                .andExpect(status().isOk())
                .andReturn();
        String mgrToken = objectMapper.readTree(mgrRes.getResponse().getContentAsString()).get("token").asText();
        assertFalse(mgrToken.isBlank());

        mockMvc.perform(get("/api/products")
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isOk());

        // Manager cannot change user roles -> 403
        mockMvc.perform(patch("/api/auth/users/2/role")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());

        // Admin can change user roles -> 200
        String adminLogin = """
                {"identifier":"admin@shelfwise.ai","password":"admin123"}
                """;
        MvcResult adminRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adminLogin))
                .andExpect(status().isOk())
                .andReturn();
        String adminToken = objectMapper.readTree(adminRes.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(patch("/api/auth/users/4/role")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"STORE_MANAGER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("STORE_MANAGER"));
    }
}
