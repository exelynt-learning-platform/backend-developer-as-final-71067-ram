package com.exelynt.booking;

import com.exelynt.booking.entity.Resource;
import com.exelynt.booking.entity.Role;
import com.exelynt.booking.entity.User;
import com.exelynt.booking.repository.ResourceRepository;
import com.exelynt.booking.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ReservationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ResourceRepository resourceRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Long resourceId;

    @BeforeEach
    void setUp() {
        Resource resource = Resource.builder()
                .name("Test Room")
                .type("ROOM")
                .description("A room for testing")
                .price(new BigDecimal("25.00"))
                .available(true)
                .build();
        resourceId = resourceRepository.save(resource).getId();

        if (!userRepository.existsByEmail("otheruser@example.com")) {
            userRepository.save(User.builder()
                    .name("Other User")
                    .email("otheruser@example.com")
                    .password(passwordEncoder.encode("Other@123"))
                    .role(Role.USER)
                    .build());
        }
    }

    @Test
    void userCanCreateReservation_ownerComesFromJwtNotRequestBody() throws Exception {
        String token = TestTokenHelper.userToken(mockMvc, objectMapper);

        String body = mockMvc.perform(post("/api/reservations")
                        .header("Authorization", token)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "resourceId", resourceId,
                                "startTime", LocalDateTime.now().plusDays(1).withNano(0).toString(),
                                "endTime", LocalDateTime.now().plusDays(1).plusHours(2).withNano(0).toString()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userEmail").value("user@example.com"))
                .andReturn().getResponse().getContentAsString();

        // price is server-determined from the resource, not client input
        double price = objectMapper.readTree(body).get("price").asDouble();
        org.junit.jupiter.api.Assertions.assertEquals(25.00, price, 0.001);
    }

    @Test
    void rejectsStartTimeNotBeforeEndTime() throws Exception {
        String token = TestTokenHelper.userToken(mockMvc, objectMapper);
        LocalDateTime start = LocalDateTime.now().plusDays(1).withNano(0);

        mockMvc.perform(post("/api/reservations")
                        .header("Authorization", token)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "resourceId", resourceId,
                                "startTime", start.toString(),
                                "endTime", start.toString()))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsOverlappingReservationOnSameResource() throws Exception {
        String token = TestTokenHelper.userToken(mockMvc, objectMapper);
        LocalDateTime start = LocalDateTime.now().plusDays(2).withNano(0);
        LocalDateTime end = start.plusHours(2);

        mockMvc.perform(post("/api/reservations")
                        .header("Authorization", token)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "resourceId", resourceId, "startTime", start.toString(), "endTime", end.toString()))))
                .andExpect(status().isCreated());

        // overlaps by one hour with the above booking
        LocalDateTime overlappingStart = start.plusHours(1);
        LocalDateTime overlappingEnd = end.plusHours(1);

        mockMvc.perform(post("/api/reservations")
                        .header("Authorization", token)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "resourceId", resourceId,
                                "startTime", overlappingStart.toString(),
                                "endTime", overlappingEnd.toString()))))
                .andExpect(status().isConflict());
    }

    @Test
    void userSeesOnlyOwnReservations_adminSeesAll() throws Exception {
        String userToken = TestTokenHelper.userToken(mockMvc, objectMapper);
        String adminToken = TestTokenHelper.adminToken(mockMvc, objectMapper);

        createReservation(userToken, resourceId, 3);

        mockMvc.perform(get("/api/reservations").header("Authorization", userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].userEmail",
                        org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("user@example.com"))));

        mockMvc.perform(get("/api/reservations").header("Authorization", adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void userCannotAccessAnotherUsersReservationById() throws Exception {
        // create a reservation owned by "otheruser" directly via the repository layer
        User other = userRepository.findByEmail("otheruser@example.com").orElseThrow();
        Resource resource = resourceRepository.findById(resourceId).orElseThrow();

        com.exelynt.booking.entity.Reservation reservation = com.exelynt.booking.entity.Reservation.builder()
                .user(other)
                .resource(resource)
                .startTime(LocalDateTime.now().plusDays(5))
                .endTime(LocalDateTime.now().plusDays(5).plusHours(1))
                .status(com.exelynt.booking.entity.ReservationStatus.PENDING)
                .price(resource.getPrice())
                .build();

        // saved via autowired repository below
        Long otherReservationId = saveReservation(reservation);

        String userToken = TestTokenHelper.userToken(mockMvc, objectMapper);
        mockMvc.perform(get("/api/reservations/" + otherReservationId).header("Authorization", userToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void filteringByStatusAndPriceRange() throws Exception {
        String userToken = TestTokenHelper.userToken(mockMvc, objectMapper);
        createReservation(userToken, resourceId, 10);

        mockMvc.perform(get("/api/reservations")
                        .header("Authorization", userToken)
                        .param("status", "PENDING")
                        .param("minPrice", "1")
                        .param("maxPrice", "100"))
                .andExpect(status().isOk());
    }

    @Test
    void paginationRejectsInvalidSize() throws Exception {
        String userToken = TestTokenHelper.userToken(mockMvc, objectMapper);
        mockMvc.perform(get("/api/reservations")
                        .header("Authorization", userToken)
                        .param("page", "0")
                        .param("size", "-1"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidSortFieldIsRejected() throws Exception {
        String userToken = TestTokenHelper.userToken(mockMvc, objectMapper);
        mockMvc.perform(get("/api/reservations")
                        .header("Authorization", userToken)
                        .param("sort", "password,desc"))
                .andExpect(status().isBadRequest());
    }

    // ---- helpers -------------------------------------------------------

    @Autowired
    private com.exelynt.booking.repository.ReservationRepository reservationRepository;

    private Long saveReservation(com.exelynt.booking.entity.Reservation reservation) {
        return reservationRepository.save(reservation).getId();
    }

    private void createReservation(String token, Long resourceId, int dayOffset) throws Exception {
        LocalDateTime start = LocalDateTime.now().plusDays(dayOffset).withNano(0);
        LocalDateTime end = start.plusHours(1);
        mockMvc.perform(post("/api/reservations")
                        .header("Authorization", token)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "resourceId", resourceId, "startTime", start.toString(), "endTime", end.toString()))))
                .andExpect(status().isCreated());
    }
}
