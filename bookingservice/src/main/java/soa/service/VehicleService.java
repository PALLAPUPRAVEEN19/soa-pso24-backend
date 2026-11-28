package soa.service;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import soa.entity.Vehicle;
import soa.entity.Booking;
import soa.exception.BadRequestException;
import soa.exception.ResourceNotFoundException;
import soa.repository.VehicleRepository;
import soa.repository.BookingRepository;
import org.springframework.beans.factory.annotation.Autowired;
import jakarta.annotation.PostConstruct;

@Service
public class VehicleService {

    private static final Logger logger = LoggerFactory.getLogger(VehicleService.class);

    private final VehicleRepository repo;

    @Autowired(required = false)
    private BookingRepository bookingRepo;

    public VehicleService(VehicleRepository repo) {
        this.repo = repo;
    }

    @Autowired
    public VehicleService(VehicleRepository repo, BookingRepository bookingRepo) {
        this.repo = repo;
        this.bookingRepo = bookingRepo;
    }

    @PostConstruct
    public void backfillOrphanVehicles() {
        if (bookingRepo == null) return;
        try {
            List<Vehicle> allVehicles = repo.findAll();
            List<Vehicle> blankVehicles = allVehicles.stream()
                    .filter(v -> v.getUserEmail() == null || v.getUserEmail().trim().isBlank())
                    .collect(java.util.stream.Collectors.toList());

            if (blankVehicles.isEmpty()) {
                logger.info("[VehicleService] No vehicles with blank user_email found. All vehicles have valid owners.");
                return;
            }

            logger.info("[VehicleService] Found {} vehicles with blank user_email. Commencing unambiguous backfill...", blankVehicles.size());

            List<Booking> allBookings = bookingRepo.findAll();

            for (Vehicle v : blankVehicles) {
                String plate = v.getVehicleNumber();
                if (plate == null || plate.trim().isBlank()) {
                    logger.warn("[VehicleBackfill] Cannot backfill vehicle ID {}: vehicle_number is null/blank. Reporting without guessing.", v.getId());
                    continue;
                }

                String normalizedPlate = plate.trim().toUpperCase();

                List<String> distinctEmails = allBookings.stream()
                        .filter(b -> b.getVehicleNumber() != null && b.getVehicleNumber().trim().equalsIgnoreCase(normalizedPlate))
                        .map(Booking::getUserEmail)
                        .filter(e -> e != null && !e.trim().isBlank())
                        .map(e -> e.trim().toLowerCase())
                        .distinct()
                        .collect(java.util.stream.Collectors.toList());

                if (distinctEmails.size() == 1) {
                    String matchedEmail = distinctEmails.get(0);
                    v.setUserEmail(matchedEmail);
                    v.setVehicleNumber(normalizedPlate);
                    repo.save(v);
                    logger.info("[VehicleBackfill] SUCCESS: Unambiguously backfilled vehicle ID {} (plate: {}) to user_email: {}", 
                            v.getId(), normalizedPlate, matchedEmail);
                } else if (distinctEmails.isEmpty()) {
                    logger.warn("[VehicleBackfill] UNMATCHED: Vehicle ID {} (plate: {}) has 0 associated bookings with email. Reporting without guessing.", 
                            v.getId(), normalizedPlate);
                } else {
                    logger.warn("[VehicleBackfill] AMBIGUOUS: Vehicle ID {} (plate: {}) associated with multiple distinct emails: {}. Reporting without guessing.", 
                            v.getId(), normalizedPlate, distinctEmails);
                }
            }
        } catch (Exception ex) {
            logger.warn("[VehicleBackfill] Note during backfill check: {}", ex.getMessage());
        }
    }

    public Vehicle createVehicle(String email, Vehicle vehicle) {
        if (email == null || email.isBlank()) {
            throw new BadRequestException("User email is required to register a vehicle");
        }
        String normalizedEmail = email.trim().toLowerCase();

        if (vehicle.getVehicleNumber() == null || vehicle.getVehicleNumber().isBlank()) {
            throw new BadRequestException("Vehicle number (registration plate) is required");
        }
        String normalizedPlate = vehicle.getVehicleNumber().trim().toUpperCase();
        vehicle.setVehicleNumber(normalizedPlate);

        logger.info("[VehicleService] Creating vehicle for user: {}, number: {}", normalizedEmail, normalizedPlate);

        if (vehicle.getVehicleName() == null || vehicle.getVehicleName().isBlank()) {
            vehicle.setVehicleName(normalizedPlate);
        } else {
            vehicle.setVehicleName(vehicle.getVehicleName().trim());
        }

        if (vehicle.getMake() != null) {
            vehicle.setMake(vehicle.getMake().trim());
        }
        if (vehicle.getModel() != null) {
            vehicle.setModel(vehicle.getModel().trim());
        }

        // Use existing existsByVehicleNumberAndUserEmail to reject duplicates
        if (repo.existsByVehicleNumberAndUserEmail(normalizedPlate, normalizedEmail) ||
            repo.existsByVehicleNumberAndUserEmailIgnoreCase(normalizedPlate, normalizedEmail)) {
            logger.warn("[VehicleService] Duplicate vehicle rejected: {} for {}", normalizedPlate, normalizedEmail);
            throw new BadRequestException("Vehicle with registration number " + normalizedPlate + " already exists in your garage");
        }

        vehicle.setUserEmail(normalizedEmail);
        Vehicle saved = repo.save(vehicle);
        logger.info("[VehicleService] Vehicle created with ID: {}", saved.getId());
        return saved;
    }

    public List<Vehicle> getAllVehicles(String email, String role) {
        logger.info("[VehicleService] Fetching vehicles for email: {}, role: {}", email, role);
        if (role != null) {
            String normalizedRole = role.toUpperCase().replace("ROLE_", "");
            if ("ADMIN".equals(normalizedRole)) {
                return repo.findAll();
            }
        }
        if (email != null && !email.isBlank()) {
            return repo.findByUserEmailIgnoreCase(email.trim().toLowerCase());
        }
        return java.util.Collections.emptyList();
    }

    public Vehicle getVehicleById(Long id, String email, String role) {
        logger.info("[VehicleService] Fetching vehicle with ID: {}", id);
        Vehicle vehicle = repo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found with id: " + id));

        String normalizedRole = role != null ? role.toUpperCase().replace("ROLE_", "") : "";
        if (!"ADMIN".equals(normalizedRole) && email != null) {
            String ownerEmail = vehicle.getUserEmail();
            if (ownerEmail == null || !ownerEmail.trim().equalsIgnoreCase(email.trim())) {
                throw new ResourceNotFoundException("Vehicle not found with id: " + id);
            }
        }
        return vehicle;
    }

    public void deleteVehicle(Long id, String email, String role) {
        logger.info("[VehicleService] Deleting vehicle with ID: {}", id);
        Vehicle vehicle = getVehicleById(id, email, role);
        repo.deleteById(vehicle.getId());
        logger.info("[VehicleService] Vehicle ID: {} deleted successfully", id);
    }
}
