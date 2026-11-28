package soa.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import soa.dto.AuthResponseDTO;
import soa.dto.RegisterRequestDTO;
import soa.exception.BadRequestException;
import soa.service.AuthService;

@SpringBootTest
@AutoConfigureMockMvc
public class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @Test
    void testRegister_Success_Returns201() throws Exception {
        when(authService.register(any(RegisterRequestDTO.class))).thenReturn("User Registered Successfully");

        String payload = """
                {
                    "userEmail": "customer@example.com",
                    "password": "password123",
                    "fullName": "Test Customer"
                }
                """;

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("User registered successfully"));
    }

    @Test
    void testRegister_ValidationFailure_BlankEmail_Returns400FieldErrors() throws Exception {
        String payload = """
                {
                    "userEmail": "",
                    "password": "password123"
                }
                """;

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.data.userEmail").exists());
    }

    @Test
    void testRegister_ValidationFailure_MalformedEmail_Returns400FieldErrors() throws Exception {
        String payload = """
                {
                    "userEmail": "not-an-email",
                    "password": "password123"
                }
                """;

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data.userEmail").exists());
    }

    @Test
    void testRegister_ValidationFailure_BlankPassword_Returns400FieldErrors() throws Exception {
        String payload = """
                {
                    "userEmail": "valid@example.com",
                    "password": ""
                }
                """;

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data.password").exists());
    }

    @Test
    void testRegister_ValidationFailure_ShortPassword_Returns400FieldErrors() throws Exception {
        String payload = """
                {
                    "userEmail": "valid@example.com",
                    "password": "123"
                }
                """;

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data.password").value("Password must be at least 6 characters"));
    }

    @Test
    void testRegister_DuplicateEmail_Returns400BadRequest() throws Exception {
        when(authService.register(any(RegisterRequestDTO.class)))
                .thenThrow(new BadRequestException("User already exists"));

        String payload = """
                {
                    "userEmail": "existing@example.com",
                    "password": "password123"
                }
                """;

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("User already exists"));
    }

    @Test
    void testRegister_AdminSelfRegistrationRejected_Returns400BadRequest() throws Exception {
        when(authService.register(any(RegisterRequestDTO.class)))
                .thenThrow(new BadRequestException("Self-registration as ADMIN is prohibited"));

        String payload = """
                {
                    "userEmail": "admin@example.com",
                    "password": "password123",
                    "role": "ADMIN"
                }
                """;

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Self-registration as ADMIN is prohibited"));
    }

    @Test
    void testLogin_Success_Returns200WithTokenAndRole() throws Exception {
        AuthResponseDTO responseDTO = new AuthResponseDTO("jwt-token-123", "user@example.com", "CUSTOMER", "Test User");
        when(authService.login(eq("user@example.com"), eq("password123"))).thenReturn(responseDTO);

        String payload = """
                {
                    "email": "user@example.com",
                    "password": "password123"
                }
                """;

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Login successful"))
                .andExpect(jsonPath("$.data.token").value("jwt-token-123"))
                .andExpect(jsonPath("$.data.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.data.userEmail").value("user@example.com"));
    }

    @Test
    void testLogin_ValidationFailure_BlankEmail_Returns400() throws Exception {
        String payload = """
                {
                    "email": "",
                    "password": "password123"
                }
                """;

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data.email").exists());
    }

    @Test
    void testLogin_ValidationFailure_BlankPassword_Returns400() throws Exception {
        String payload = """
                {
                    "email": "user@example.com",
                    "password": ""
                }
                """;

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data.password").exists());
    }

    @Test
    void testLogin_WrongPasswordOrUnknownUser_Returns401() throws Exception {
        when(authService.login(anyString(), anyString())).thenReturn(null);

        String payload = """
                {
                    "email": "user@example.com",
                    "password": "wrongpassword"
                }
                """;

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid Credentials"));
    }
}
