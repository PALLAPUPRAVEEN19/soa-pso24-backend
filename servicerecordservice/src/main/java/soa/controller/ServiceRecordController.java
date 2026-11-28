package soa.controller;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import org.springframework.security.access.prepost.PreAuthorize;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import soa.dto.ApiResponse;
import soa.dto.ServiceRecordDTO;
import soa.entity.ServiceRecord;
import soa.service.ServiceRecordService;

@RestController
@RequestMapping("/api/records")
public class ServiceRecordController {

    private static final Logger logger = LoggerFactory.getLogger(ServiceRecordController.class);

    private final ServiceRecordService service;

    public ServiceRecordController(ServiceRecordService service) {
        this.service = service;
    }

    // ✅ CREATE
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'TECHNICIAN')")
    public ResponseEntity<ApiResponse<ServiceRecord>> createRecord(
            @Valid @RequestBody ServiceRecordDTO dto,
            HttpServletRequest request) {

        logger.info("Creating service record for booking ID: {}", dto.getBookingId());
        String jwtToken = request.getHeader("Authorization");

        ServiceRecord record = service.createRecord(dto, jwtToken);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Service record created successfully", record));
    }

    // ✅ GET ALL
    @GetMapping
    public ResponseEntity<ApiResponse<List<ServiceRecord>>> getAllRecords(
            java.security.Principal principal,
            HttpServletRequest request) {

        logger.info("Fetching service records");

        String email = principal != null ? principal.getName() : null;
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

        String jwtToken = request != null ? request.getHeader("Authorization") : null;

        List<ServiceRecord> records = service.getAllRecords(email, role, jwtToken);

        return ResponseEntity.ok(
                ApiResponse.success("Service records fetched successfully", records));
    }


    // ✅ GET BY ID
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ServiceRecord>> getRecordById(@PathVariable Long id) {

        logger.info("Fetching service record with ID: {}", id);

        ServiceRecord record = service.getRecordById(id);

        return ResponseEntity.ok(
                ApiResponse.success("Service record fetched successfully", record));
    }

    // ✅ GET BY VEHICLE ID
    @GetMapping("/vehicle/{vehicleId}")
    public ResponseEntity<ApiResponse<List<ServiceRecord>>> getRecordsByVehicleId(
            @PathVariable Long vehicleId) {

        logger.info("Fetching records for vehicle ID: {}", vehicleId);

        List<ServiceRecord> records = service.getRecordsByVehicleId(vehicleId);

        return ResponseEntity.ok(
                ApiResponse.success("Service records fetched successfully", records));
    }

    // ✅ UPDATE
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'TECHNICIAN')")
    public ResponseEntity<ApiResponse<ServiceRecord>> updateRecord(
            @PathVariable Long id,
            @Valid @RequestBody ServiceRecordDTO dto) {

        logger.info("Updating service record ID: {}", id);

        ServiceRecord updated = service.updateRecord(id, dto);

        return ResponseEntity.ok(
                ApiResponse.success("Service record updated successfully", updated));
    }

    // ✅ DELETE (added for completeness)
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteRecord(@PathVariable Long id) {

        logger.info("Deleting service record ID: {}", id);

        service.deleteRecord(id);

        return ResponseEntity.ok(
                ApiResponse.success("Service record deleted successfully", null));
    }
}