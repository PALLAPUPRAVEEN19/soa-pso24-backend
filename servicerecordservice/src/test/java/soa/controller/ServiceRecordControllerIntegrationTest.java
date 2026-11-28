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
import soa.dto.ServiceRecordDTO;
import soa.entity.ServiceRecord;
import soa.repository.ServiceRecordRepository;
import soa.service.ServiceRecordService;
import soa.util.JwtUtil;

import java.time.LocalDate;
import java.util.Date;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class ServiceRecordControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    @MockitoBean
    private ServiceRecordService serviceRecordService;

    @MockitoBean
    private ServiceRecordRepository serviceRecordRepository;

    private final String secret = "mysecretkeymysecretkeymysecretkey";

    @Test
    void testGetAllRecords_WithoutToken_ReturnsUnauthorizedJson() throws Exception {
        mockMvc.perform(get("/api/records"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Unauthorized")));
    }

    @Test
    void testGetAllRecords_WithMalformedToken_ReturnsUnauthorizedJson() throws Exception {
        mockMvc.perform(get("/api/records")
                        .header("Authorization", "Bearer bad-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Unauthorized")));
    }

    @Test
    void testGetAllRecords_WithExpiredToken_ReturnsUnauthorizedJson() throws Exception {
        String expiredToken = Jwts.builder()
                .setSubject("user@example.com")
                .claim("role", "CUSTOMER")
                .setIssuedAt(new Date(System.currentTimeMillis() - 100_000))
                .setExpiration(new Date(System.currentTimeMillis() - 10_000))
                .signWith(Keys.hmacShaKeyFor(secret.getBytes()), SignatureAlgorithm.HS256)
                .compact();

        mockMvc.perform(get("/api/records")
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Unauthorized")));
    }

    @Test
    void testGetAllRecords_WithValidToken_ReturnsSuccess() throws Exception {
        String token = jwtUtil.generateToken("technician@example.com", "ADMIN");
        when(serviceRecordService.getAllRecords(any(), any(), any())).thenReturn(List.of());

        mockMvc.perform(get("/api/records")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testCreateRecord_CustomerRole_ReturnsForbiddenJson() throws Exception {
        String customerToken = jwtUtil.generateToken("customer@example.com", "CUSTOMER");
        String payload = """
                {
                    "vehicleId": 101,
                    "bookingId": 1,
                    "workPerformed": "Brake Replacement"
                }
                """;

        mockMvc.perform(post("/api/records")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Forbidden")));
    }

    @Test
    void testCreateRecord_TechnicianRole_ReturnsCreatedJson() throws Exception {
        String techToken = jwtUtil.generateToken("tech@example.com", "TECHNICIAN");
        ServiceRecord record = new ServiceRecord();
        record.setRecordId(55L);
        record.setWorkPerformed("Brake Replacement");

        when(serviceRecordService.createRecord(any(ServiceRecordDTO.class), anyString())).thenReturn(record);

        String payload = """
                {
                    "vehicleId": 101,
                    "bookingId": 1,
                    "workPerformed": "Brake Replacement"
                }
                """;

        mockMvc.perform(post("/api/records")
                        .header("Authorization", "Bearer " + techToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.recordId").value(55L));
    }

    @Test
    void testCreateRecord_ValidationFailure_BlankWorkPerformed_Returns400() throws Exception {
        String techToken = jwtUtil.generateToken("tech@example.com", "TECHNICIAN");
        String payload = """
                {
                    "vehicleId": 101,
                    "bookingId": 1,
                    "workPerformed": "   "
                }
                """;

        mockMvc.perform(post("/api/records")
                        .header("Authorization", "Bearer " + techToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data.workPerformed").exists());
    }

    @Test
    void testDeleteRecord_CustomerRole_ReturnsForbiddenJson() throws Exception {
        String customerToken = jwtUtil.generateToken("customer@example.com", "CUSTOMER");

        mockMvc.perform(delete("/api/records/10")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Forbidden")));
    }

    @Test
    void testDeleteRecord_AdminRole_ReturnsSuccessJson() throws Exception {
        String adminToken = jwtUtil.generateToken("admin@example.com", "ADMIN");
        doNothing().when(serviceRecordService).deleteRecord(10L);

        mockMvc.perform(delete("/api/records/10")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
