package soa.filter;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import soa.service.GatewayService;
import soa.util.JwtUtil;

import java.util.Date;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
public class GatewayJwtFilterTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    @MockitoBean
    private GatewayService gatewayService;

    private final String secret = "mysecretkeymysecretkeymysecretkey";

    @Test
    void testMissingToken_ProtectedEndpoint_Returns401Json() throws Exception {
        mockMvc.perform(get("/gateway/bookingservice/api/bookings"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Authorization header")));
    }

    @Test
    void testMalformedToken_ProtectedEndpoint_Returns401Json() throws Exception {
        mockMvc.perform(get("/gateway/bookingservice/api/bookings")
                        .header("Authorization", "Bearer invalid.malformed.jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Invalid or expired")));
    }

    @Test
    void testExpiredToken_ProtectedEndpoint_Returns401Json() throws Exception {
        String expiredToken = Jwts.builder()
                .setSubject("user@example.com")
                .claim("role", "CUSTOMER")
                .setIssuedAt(new Date(System.currentTimeMillis() - 100_000))
                .setExpiration(new Date(System.currentTimeMillis() - 10_000))
                .signWith(Keys.hmacShaKeyFor(secret.getBytes()), SignatureAlgorithm.HS256)
                .compact();

        mockMvc.perform(get("/gateway/bookingservice/api/bookings")
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Invalid or expired")));
    }

    @Test
    void testPublicEndpoint_Login_AllowsWithoutToken() throws Exception {
        mockMvc.perform(post("/gateway/authservice/api/auth/login"))
                .andExpect(status().isOk());
    }

    @Test
    void testPublicEndpoint_Register_AllowsWithoutToken() throws Exception {
        mockMvc.perform(post("/gateway/authservice/api/auth/register"))
                .andExpect(status().isOk());
    }
}
