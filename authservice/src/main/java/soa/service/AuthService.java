package soa.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import soa.dto.AuthResponseDTO;
import soa.dto.RegisterRequestDTO;
import soa.dto.TechnicianDTO;
import soa.entity.Users;
import soa.exception.BadRequestException;
import soa.repository.UserRepository;
import soa.util.JwtUtil;

import java.util.List;
import java.util.Optional;

@Service
public class AuthService {

    private final UserRepository repo;
    private final JwtUtil jwtUtil;
    private final PasswordEncoder encoder;

    public AuthService(UserRepository repo, JwtUtil jwtUtil, PasswordEncoder encoder) {
        this.repo = repo;
        this.jwtUtil = jwtUtil;
        this.encoder = encoder;
    }

    // REGISTER
    public String register(Users user) {

        // Reject ADMIN self-registration
        if (user.getRole() != null && (user.getRole().equalsIgnoreCase("ADMIN") || user.getRole().equalsIgnoreCase("ADMINISTRATOR"))) {
            throw new BadRequestException("Self-registration as ADMIN is prohibited");
        }

        Optional<Users> existing = repo.findByUserEmail(user.getUserEmail());

        if (existing.isPresent()) {
            throw new BadRequestException("User already exists");
        }

        user.setPassword(encoder.encode(user.getPassword()));

        if (user.getRole() == null || user.getRole().isBlank()) {
            user.setRole("USER");
        }

        repo.save(user);

        return "User Registered Successfully";
    }

    public String register(RegisterRequestDTO dto) {
        Users user = new Users();
        user.setUserEmail(dto.getUserEmail());
        user.setPassword(dto.getPassword());
        user.setRole(dto.getRole());
        user.setFullName(dto.getFullName());
        user.setPhone(dto.getPhone());
        user.setExperience(dto.getExperience());
        return register(user);
    }

    /**
     * NOTE: Hardcoding an admin credential is a reasonable simplification for an academic/demo project,
     * but this login should never be used in a real production deployment!
     */
    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    public void initAdminUser() {
        String adminEmail = "admin@precisionauto.com";
        if (repo.findByUserEmail(adminEmail).isEmpty()) {
            Users admin = new Users();
            admin.setUserEmail(adminEmail);
            admin.setPassword(encoder.encode("password123"));
            admin.setRole("ADMIN");
            admin.setFullName("System Administrator");
            admin.setPhone("555-000-0000");
            repo.save(admin);
            System.out.println("==========================================================================");
            System.out.println("🔑 SEEDED DEFAULT ADMIN USER ON STARTUP:");
            System.out.println("   Email: " + adminEmail);
            System.out.println("   Password: password123");
            System.out.println("   Role: ADMIN");
            System.out.println("==========================================================================");
        }
    }

    // LOGIN
    public AuthResponseDTO login(String email, String password) {

        Optional<Users> userOptional = repo.findByUserEmail(email);

        if (userOptional.isPresent()) {
            Users user = userOptional.get();
            if (encoder.matches(password, user.getPassword())) {

                String token = jwtUtil.generateToken(
                        user.getUserEmail(),
                        user.getRole()
                );

                return new AuthResponseDTO(token, user.getUserEmail(), user.getRole(), user.getFullName());
            }
        }

        return null;
    }

    public List<TechnicianDTO> getTechnicians() {
        return repo.findByRoleIgnoreCaseOrderByIdAsc("TECHNICIAN").stream()
                .map(u -> new TechnicianDTO(u.getId(), u.getUserEmail(), u.getFullName(), u.getExperience()))
                .toList();
    }
}