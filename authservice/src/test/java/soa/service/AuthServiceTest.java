package soa.service;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import soa.dto.AuthResponseDTO;
import soa.dto.RegisterRequestDTO;
import soa.entity.Users;
import soa.exception.BadRequestException;
import soa.repository.UserRepository;
import soa.util.JwtUtil;

@ExtendWith(MockitoExtension.class)
public class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private AuthService authService;

    private Users user;

    @BeforeEach
    void setUp() {
        user = new Users();
        user.setUserEmail("customer@test.com");
        user.setPassword("password123");
        user.setRole("CUSTOMER");
        user.setFullName("Test Customer");
    }

    @Test
    void testRegister_Success() {
        when(userRepository.findByUserEmail("customer@test.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("password123")).thenReturn("encodedPassword");
        when(userRepository.save(any(Users.class))).thenReturn(user);

        String result = authService.register(user);

        assertEquals("User Registered Successfully", result);
        verify(userRepository).save(user);
        assertEquals("encodedPassword", user.getPassword());
    }

    @Test
    void testRegisterDTO_Success() {
        RegisterRequestDTO dto = new RegisterRequestDTO();
        dto.setUserEmail("new@test.com");
        dto.setPassword("secret123");
        dto.setFullName("New User");

        when(userRepository.findByUserEmail("new@test.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("secret123")).thenReturn("encodedSecret");
        when(userRepository.save(any(Users.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String result = authService.register(dto);

        assertEquals("User Registered Successfully", result);
        verify(userRepository).save(any(Users.class));
    }

    @Test
    void testRegister_DuplicateEmail_ThrowsBadRequestException() {
        when(userRepository.findByUserEmail("customer@test.com")).thenReturn(Optional.of(user));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> authService.register(user));
        assertEquals("User already exists", ex.getMessage());
        verify(userRepository, never()).save(any());
    }

    @Test
    void testRegister_AdminRole_Prohibited_ThrowsBadRequestException() {
        user.setRole("ADMIN");

        BadRequestException ex = assertThrows(BadRequestException.class, () -> authService.register(user));
        assertTrue(ex.getMessage().contains("ADMIN is prohibited"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void testRegister_AdministratorRole_Prohibited_ThrowsBadRequestException() {
        user.setRole("ADMINISTRATOR");

        BadRequestException ex = assertThrows(BadRequestException.class, () -> authService.register(user));
        assertTrue(ex.getMessage().contains("ADMIN is prohibited"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void testRegister_DefaultRole_WhenBlank() {
        user.setRole("   ");
        when(userRepository.findByUserEmail("customer@test.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("encoded");
        when(userRepository.save(any(Users.class))).thenReturn(user);

        authService.register(user);

        assertEquals("USER", user.getRole());
    }

    @Test
    void testLogin_Success_ReturnsTokenAndRole() {
        when(userRepository.findByUserEmail("customer@test.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "password123")).thenReturn(true);
        when(jwtUtil.generateToken("customer@test.com", "CUSTOMER")).thenReturn("mock-jwt-token");

        AuthResponseDTO response = authService.login("customer@test.com", "password123");

        assertNotNull(response);
        assertEquals("mock-jwt-token", response.getToken());
        assertEquals("customer@test.com", response.getUserEmail());
        assertEquals("CUSTOMER", response.getRole());
        assertEquals("Test Customer", response.getFullName());
    }

    @Test
    void testLogin_WrongPassword_ReturnsNull() {
        when(userRepository.findByUserEmail("customer@test.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrongPassword", "password123")).thenReturn(false);

        AuthResponseDTO response = authService.login("customer@test.com", "wrongPassword");

        assertNull(response);
    }

    @Test
    void testLogin_UnknownUser_ReturnsNull() {
        when(userRepository.findByUserEmail("unknown@test.com")).thenReturn(Optional.empty());

        AuthResponseDTO response = authService.login("unknown@test.com", "password123");

        assertNull(response);
    }

    @Test
    void testInitAdminUser_CreatesAdmin_WhenMissing() {
        when(userRepository.findByUserEmail("admin@precisionauto.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("password123")).thenReturn("encodedAdminPass");

        authService.initAdminUser();

        verify(userRepository).save(argThat(u ->
                "admin@precisionauto.com".equals(u.getUserEmail()) && "ADMIN".equals(u.getRole())));
    }

    @Test
    void testInitAdminUser_Skips_WhenAlreadyExists() {
        when(userRepository.findByUserEmail("admin@precisionauto.com")).thenReturn(Optional.of(new Users()));

        authService.initAdminUser();

        verify(userRepository, never()).save(any());
    }
}
