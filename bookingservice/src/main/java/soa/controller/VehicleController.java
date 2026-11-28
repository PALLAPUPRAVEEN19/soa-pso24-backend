package soa.controller;

import java.security.Principal;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import soa.dto.ApiResponse;
import soa.entity.Vehicle;
import soa.service.VehicleService;

@RestController
@RequestMapping("/api/vehicles")
public class VehicleController {

    private static final Logger logger = LoggerFactory.getLogger(VehicleController.class);

    private final VehicleService service;

    public VehicleController(VehicleService service) {
        this.service = service;
    }

    private String getRoleFromPrincipal(Principal principal) {
        String role = null;
        if (principal instanceof org.springframework.security.core.Authentication auth) {
            role = auth.getAuthorities().stream()
                    .map(a -> a.getAuthority())
                    .findFirst()
                    .orElse(null);
        } else if (org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication() != null) {
            var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
            role = auth.getAuthorities().stream()
                    .map(a -> a.getAuthority())
                    .findFirst()
                    .orElse(null);
        }
        return role;
    }

    // ✅ Create vehicle
    @PostMapping
    public ResponseEntity<ApiResponse<Vehicle>> createVehicle(@Valid @RequestBody Vehicle vehicle, Principal principal) {
        String email = principal != null ? principal.getName() : null;
        logger.info("POST /api/vehicles — Creating vehicle for user: {}", email);
        Vehicle created = service.createVehicle(email, vehicle);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Vehicle created successfully", created));
    }

    // ✅ Get vehicles (Customer sees own, Admin sees all)
    @GetMapping
    public ResponseEntity<ApiResponse<List<Vehicle>>> getAllVehicles(Principal principal) {
        String email = principal != null ? principal.getName() : null;
        String role = getRoleFromPrincipal(principal);
        logger.info("GET /api/vehicles — Fetching vehicles for user: {}, role: {}", email, role);
        List<Vehicle> vehicles = service.getAllVehicles(email, role);
        return ResponseEntity.ok(ApiResponse.success("Vehicles fetched successfully", vehicles));
    }

    // ✅ Get vehicle by ID
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Vehicle>> getVehicleById(@PathVariable Long id, Principal principal) {
        String email = principal != null ? principal.getName() : null;
        String role = getRoleFromPrincipal(principal);
        logger.info("GET /api/vehicles/{} — Fetching vehicle", id);
        Vehicle vehicle = service.getVehicleById(id, email, role);
        return ResponseEntity.ok(ApiResponse.success("Vehicle fetched successfully", vehicle));
    }

    // ✅ Delete vehicle by ID
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<String>> deleteVehicle(@PathVariable Long id, Principal principal) {
        String email = principal != null ? principal.getName() : null;
        String role = getRoleFromPrincipal(principal);
        logger.info("DELETE /api/vehicles/{} — Deleting vehicle", id);
        service.deleteVehicle(id, email, role);
        return ResponseEntity.ok(ApiResponse.success("Vehicle deleted successfully", "Vehicle with id " + id + " has been deleted"));
    }
}
