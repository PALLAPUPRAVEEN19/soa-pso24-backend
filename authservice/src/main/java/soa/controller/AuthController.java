package soa.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import jakarta.validation.Valid;
import soa.dto.ApiResponse;
import soa.dto.AuthResponseDTO;
import soa.dto.LoginRequestDTO;
import soa.dto.RegisterRequestDTO;
import soa.dto.TechnicianDTO;
import soa.service.AuthService;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService service;

    public AuthController(AuthService service) {
        this.service = service;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<String>> register(@Valid @RequestBody RegisterRequestDTO user) {
        String msg = service.register(user);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("User registered successfully", msg));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponseDTO>> login(@Valid @RequestBody LoginRequestDTO req) {
        AuthResponseDTO authResponse = service.login(req.getEmail(), req.getPassword());

        if (authResponse == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("Invalid Credentials"));
        }

        return ResponseEntity.ok(ApiResponse.success("Login successful", authResponse));
    }

    @GetMapping("/test")
    public ResponseEntity<ApiResponse<String>> test(Authentication auth) {
        return ResponseEntity.ok(ApiResponse.success("JWT test successful", "JWT Working for: " + auth.getName()));
    }

    @GetMapping("/technicians")
    public ResponseEntity<ApiResponse<List<TechnicianDTO>>> getTechnicians() {
        return ResponseEntity.ok(ApiResponse.success("Technicians fetched successfully", service.getTechnicians()));
    }
}