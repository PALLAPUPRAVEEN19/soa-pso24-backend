package soa.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import soa.util.JwtUtil;

import java.util.Date;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AuthSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    private final String secret = "mysecretkeymysecretkeymysecretkey";

    @Test
    void whenMissingToken_thenReturns401Json() throws Exception {
        mockMvc.perform(get("/api/auth/test"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Unauthorized")));
    }

    @Test
    void whenMalformedToken_thenReturns401Json() throws Exception {
        mockMvc.perform(get("/api/auth/test")
                        .header("Authorization", "Bearer invalid-token-string"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Unauthorized")));
    }

    @Test
    void whenExpiredToken_thenReturns401Json() throws Exception {
        String expiredToken = Jwts.builder()
                .setSubject("user@test.com")
                .claim("role", "USER")
                .setIssuedAt(new Date(System.currentTimeMillis() - 100_000))
                .setExpiration(new Date(System.currentTimeMillis() - 10_000))
                .signWith(Keys.hmacShaKeyFor(secret.getBytes()), SignatureAlgorithm.HS256)
                .compact();

        mockMvc.perform(get("/api/auth/test")
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Unauthorized")));
    }

    @Test
    void whenTamperedToken_thenReturns401Json() throws Exception {
        String differentSecretKey = "differentsecretkeydifferentsecret123";
        String tamperedToken = Jwts.builder()
                .setSubject("admin@test.com")
                .claim("role", "ADMIN")
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(differentSecretKey.getBytes()), SignatureAlgorithm.HS256)
                .compact();

        mockMvc.perform(get("/api/auth/test")
                        .header("Authorization", "Bearer " + tamperedToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Unauthorized")));
    }

    @Test
    void whenWrongRole_thenReturns403Json() throws Exception {
        String userToken = jwtUtil.generateToken("user@test.com", "USER");

        mockMvc.perform(get("/api/admin/test")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Forbidden")));
    }

    @Test
    void whenAdminRole_accessAdminTest_thenReturns200Json() throws Exception {
        String adminToken = jwtUtil.generateToken("admin@test.com", "ADMIN");

        mockMvc.perform(get("/api/admin/test")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void whenUserRole_accessUserTest_thenReturns200Json() throws Exception {
        String userToken = jwtUtil.generateToken("user@test.com", "USER");

        mockMvc.perform(get("/api/user/test")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void whenValidToken_accessAuthTest_thenReturns200Json() throws Exception {
        String token = jwtUtil.generateToken("any@test.com", "USER");

        mockMvc.perform(get("/api/auth/test")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data", containsString("any@test.com")));
    }
}
