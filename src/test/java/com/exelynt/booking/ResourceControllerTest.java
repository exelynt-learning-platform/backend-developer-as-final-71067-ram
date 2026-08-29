package com.exelynt.booking;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ResourceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void adminCanCreateResource() throws Exception {
        String token = TestTokenHelper.adminToken(mockMvc, objectMapper);

        mockMvc.perform(post("/api/resources")
                        .header("Authorization", token)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Conference Room A",
                                "type", "ROOM",
                                "description", "Large room with projector",
                                "price", 50.00,
                                "available", true))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("Conference Room A"));
    }

    @Test
    void userCannotCreateResource() throws Exception {
        String token = TestTokenHelper.userToken(mockMvc, objectMapper);

        mockMvc.perform(post("/api/resources")
                        .header("Authorization", token)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Conference Room B",
                                "type", "ROOM",
                                "description", "desc",
                                "price", 20.00,
                                "available", true))))
                .andExpect(status().isForbidden());
    }

    @Test
    void userCanReadResources() throws Exception {
        String token = TestTokenHelper.userToken(mockMvc, objectMapper);

        mockMvc.perform(get("/api/resources").header("Authorization", token))
                .andExpect(status().isOk());
    }

    @Test
    void unauthenticatedRequestIsRejected() throws Exception {
        mockMvc.perform(get("/api/resources"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminCanDeleteResource() throws Exception {
        String adminToken = TestTokenHelper.adminToken(mockMvc, objectMapper);

        String createBody = mockMvc.perform(post("/api/resources")
                        .header("Authorization", adminToken)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Deletable Room",
                                "type", "ROOM",
                                "description", "temp",
                                "price", 10.00,
                                "available", true))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        Long id = objectMapper.readTree(createBody).get("id").asLong();

        mockMvc.perform(delete("/api/resources/" + id).header("Authorization", adminToken))
                .andExpect(status().isNoContent());
    }

    @Test
    void userCannotDeleteResource() throws Exception {
        String userToken = TestTokenHelper.userToken(mockMvc, objectMapper);
        mockMvc.perform(delete("/api/resources/1").header("Authorization", userToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void gettingMissingResourceReturns404() throws Exception {
        String token = TestTokenHelper.adminToken(mockMvc, objectMapper);
        mockMvc.perform(get("/api/resources/999999").header("Authorization", token))
                .andExpect(status().isNotFound());
    }
}
