package soa.controller;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import soa.client.BillingClient;
import soa.client.RecordClient;
import soa.entity.Booking;
import soa.repository.BookingRepository;
import soa.util.JwtUtil;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class BookingControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    @MockitoBean
    private BookingRepository bookingRepository;

    @MockitoBean
    private RecordClient recordClient;

    @MockitoBean
    private BillingClient billingClient;

    private final String secret = "mysecretkeymysecretkeymysecretkey";

    @Test
    void testGetAllBookings_WithoutToken_ReturnsUnauthorizedJson() throws Exception {
        mockMvc.perform(get("/api/bookings"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Unauthorized")));
    }

    @Test
    void testGetAllBookings_WithMalformedToken_ReturnsUnauthorizedJson() throws Exception {
        mockMvc.perform(get("/api/bookings")
                        .header("Authorization", "Bearer invalid-malformed-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Unauthorized")));
    }

    @Test
    void testGetAllBookings_WithExpiredToken_ReturnsUnauthorizedJson() throws Exception {
        String expiredToken = Jwts.builder()
                .setSubject("user@example.com")
                .claim("role", "CUSTOMER")
                .setIssuedAt(new Date(System.currentTimeMillis() - 100_000))
                .setExpiration(new Date(System.currentTimeMillis() - 10_000))
                .signWith(Keys.hmacShaKeyFor(secret.getBytes()), SignatureAlgorithm.HS256)
                .compact();

        mockMvc.perform(get("/api/bookings")
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Unauthorized")));
    }

    @Test
    void testGetAllBookings_WithCustomerToken_ReturnsSuccess() throws Exception {
        String token = jwtUtil.generateToken("user@example.com", "CUSTOMER");
        when(bookingRepository.findByUserEmail("user@example.com")).thenReturn(List.of());

        mockMvc.perform(get("/api/bookings")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testGetAllBookings_WithAdminToken_ReturnsSuccess() throws Exception {
        String token = jwtUtil.generateToken("admin@example.com", "ADMIN");
        when(bookingRepository.findAll()).thenReturn(List.of());

        mockMvc.perform(get("/api/bookings")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testDeleteBooking_CustomerRole_ReturnsForbiddenJson() throws Exception {
        String customerToken = jwtUtil.generateToken("user@example.com", "CUSTOMER");

        mockMvc.perform(delete("/api/bookings/1")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Forbidden")));
    }

    @Test
    void testDeleteBooking_AdminRole_ReturnsSuccessJson() throws Exception {
        String adminToken = jwtUtil.generateToken("admin@example.com", "ADMIN");
        Booking b = new Booking();
        b.setId(1L);
        b.setUserEmail("user@example.com");
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(b));

        mockMvc.perform(delete("/api/bookings/1")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testCreateBooking_ValidationFailure_BlankVehicleNumber_Returns400() throws Exception {
        String token = jwtUtil.generateToken("user@example.com", "CUSTOMER");
        String payload = """
                {
                    "vehicleNumber": "   ",
                    "serviceType": "Oil Change",
                    "date": "2026-11-01"
                }
                """;

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data.vehicleNumber").exists());
    }

    @Test
    void testCreateBooking_ValidationFailure_NegativeCost_Returns400() throws Exception {
        String token = jwtUtil.generateToken("user@example.com", "CUSTOMER");
        String payload = """
                {
                    "vehicleNumber": "KA-01-1234",
                    "serviceType": "Oil Change",
                    "date": "2026-11-01",
                    "cost": -50.00
                }
                """;

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data.cost").exists());
    }

    @Test
    void testCompleteBooking_CustomerRole_ReturnsForbiddenJson() throws Exception {
        String customerToken = jwtUtil.generateToken("user@example.com", "CUSTOMER");

        mockMvc.perform(put("/api/bookings/1/complete")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Forbidden")));
    }

    @Test
    void testCompleteBooking_TechnicianRole_ReturnsSuccessJson() throws Exception {
        String techToken = jwtUtil.generateToken("tech@example.com", "TECHNICIAN");
        Booking b = new Booking();
        b.setId(1L);
        b.setStatus("Scheduled");
        b.setServiceType("Inspection");
        b.setDate(LocalDate.now().toString());

        when(bookingRepository.findById(1L)).thenReturn(Optional.of(b));
        when(bookingRepository.save(any(Booking.class))).thenReturn(b);
        when(recordClient.createRecord(anyMap(), any())).thenReturn(Map.of("recordId", 123L));

        mockMvc.perform(put("/api/bookings/1/complete")
                        .header("Authorization", "Bearer " + techToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testGetAvailability_WithoutToken_ReturnsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/bookings/availability").param("date", LocalDate.now().plusDays(1).toString()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void testGetAvailability_WithCustomerToken_ReturnsCountsOnly() throws Exception {
        String token = jwtUtil.generateToken("user@example.com", "CUSTOMER");
        String tomorrow = LocalDate.now().plusDays(1).toString();
        Booking b = new Booking();
        b.setTimeSlot("10:00 AM");
        b.setCustomerName("Secret Name");
        when(bookingRepository.findActiveByDate(tomorrow)).thenReturn(List.of(b));

        mockMvc.perform(get("/api/bookings/availability")
                        .param("date", tomorrow)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.date").value(tomorrow))
                .andExpect(jsonPath("$.data.slots[1].timeSlot").value("10:00 AM"))
                .andExpect(jsonPath("$.data.slots[1].totalBays").value(3))
                .andExpect(jsonPath("$.data.slots[1].booked").value(1))
                .andExpect(jsonPath("$.data.slots[1].freeBays").value(2))
                .andExpect(jsonPath("$.data.slots[1].available").value(true));
    }

    @Test
    void testGetAvailability_PastDate_ReturnsBadRequest() throws Exception {
        String token = jwtUtil.generateToken("user@example.com", "CUSTOMER");
        String yesterday = LocalDate.now().minusDays(1).toString();

        mockMvc.perform(get("/api/bookings/availability")
                        .param("date", yesterday)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }
}
