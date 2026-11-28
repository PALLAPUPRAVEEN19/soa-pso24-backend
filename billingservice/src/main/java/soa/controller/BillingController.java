package soa.controller;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import org.springframework.security.access.prepost.PreAuthorize;
import jakarta.validation.Valid;
import soa.dto.ApiResponse;
import soa.dto.BillDTO;
import soa.entity.Bill;
import soa.service.BillingService;

@RestController
@RequestMapping("/api/bills")
public class BillingController {

    private static final Logger logger = LoggerFactory.getLogger(BillingController.class);

    private final BillingService service;

    public BillingController(BillingService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'TECHNICIAN')")
    public ResponseEntity<ApiResponse<Bill>> createBill(@Valid @RequestBody BillDTO dto) {
        logger.info("POST /api/bills — Creating bill for booking ID: {}", dto.getBookingId());
        Bill bill = service.createBill(dto);
        logger.info("Bill created with ID: {}", bill.getBillId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Bill created successfully", bill));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<Bill>>> getAllBills(
            java.security.Principal principal,
            jakarta.servlet.http.HttpServletRequest request) {

        logger.info("GET /api/bills — Fetching bills");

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

        List<Bill> bills = service.getAllBills(email, role, jwtToken);
        return ResponseEntity.ok(ApiResponse.success("Bills fetched successfully", bills));
    }


    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Bill>> getBillById(@PathVariable Long id) {
        logger.info("GET /api/bills/{} — Fetching bill", id);
        Bill bill = service.getBillById(id);
        return ResponseEntity.ok(ApiResponse.success("Bill fetched successfully", bill));
    }

    @GetMapping("/booking/{bookingId}")
    public ResponseEntity<ApiResponse<List<Bill>>> getBillsByBookingId(@PathVariable Long bookingId) {
        logger.info("GET /api/bills/booking/{} — Fetching bills by booking", bookingId);
        List<Bill> bills = service.getBillsByBookingId(bookingId);
        return ResponseEntity.ok(ApiResponse.success("Bills fetched successfully", bills));
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Bill>> updateStatus(@PathVariable Long id,
                                                           @RequestBody java.util.Map<String, String> body) {
        String status = body.get("status");
        if (status == null || status.isBlank()) {
            throw new soa.exception.BadRequestException("Status must be provided");
        }
        logger.info("PUT /api/bills/{}/status — Updating status to: {}", id, status);
        Bill bill = service.updateBillStatus(id, status);
        logger.info("Bill ID: {} status updated to: {}", id, status);
        return ResponseEntity.ok(ApiResponse.success("Bill status updated successfully", bill));
    }

    @PutMapping("/{id}/pay")
    public ResponseEntity<ApiResponse<Bill>> processPayment(@PathVariable Long id) {
        logger.info("PUT /api/bills/{}/pay — Processing payment for bill", id);
        Bill bill = service.processPayment(id);
        logger.info("Bill ID: {} status updated to PAID", id);
        return ResponseEntity.ok(ApiResponse.success("Payment processed successfully", bill));
    }
}
