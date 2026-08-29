package com.exelynt.booking;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Small shared helper for integration tests to obtain a real JWT via /auth/login. */
final class TestTokenHelper {

    private TestTokenHelper() {
    }

    static String login(MockMvc mockMvc, ObjectMapper objectMapper, String email, String password) throws Exception {
        String body = mockMvc.perform(post("/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode node = objectMapper.readTree(body);
        return "Bearer " + node.get("token").asText();
    }

    static String adminToken(MockMvc mockMvc, ObjectMapper objectMapper) throws Exception {
        return login(mockMvc, objectMapper, "admin@example.com", "Admin@123");
    }

    static String userToken(MockMvc mockMvc, ObjectMapper objectMapper) throws Exception {
        return login(mockMvc, objectMapper, "user@example.com", "User@123");
    }
}
