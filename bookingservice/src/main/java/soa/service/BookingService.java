package soa.service;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import soa.client.RecordClient;
import soa.client.BillingClient;
import soa.dto.BookingRequestDTO;
import soa.entity.Booking;
import soa.exception.BadRequestException;
import soa.exception.ResourceNotFoundException;
import soa.exception.ServiceUnavailableException;
import soa.repository.BookingRepository;
import org.springframework.security.access.AccessDeniedException;

import soa.entity.Vehicle;
import soa.repository.VehicleRepository;

@Service
public class BookingService {

    private static final Logger logger = LoggerFactory.getLogger(BookingService.class);

    private final BookingRepository repo;
    private final VehicleRepository vehicleRepository;
    private final RecordClient recordClient;
    private final BillingClient billingClient;

    public BookingService(BookingRepository repo,
            VehicleRepository vehicleRepository,
            RecordClient recordClient, BillingClient billingClient) {
        this.repo = repo;
        this.vehicleRepository = vehicleRepository;
        this.recordClient = recordClient;
        this.billingClient = billingClient;
    }

    public Booking createBooking(String email, BookingRequestDTO dto) {
        return createBooking(email, null, dto);
    }

    public Booking createBooking(String email, String role, BookingRequestDTO dto) {
        if (email == null || email.isBlank()) {
            throw new BadRequestException("User email is required for booking");
        }
        String normalizedEmail = email.trim().toLowerCase();

        Long vehicleId = dto.getVehicleId();
        String vehicleNumber = dto.getVehicleNumber() != null ? dto.getVehicleNumber().trim().toUpperCase() : null;

        // Step 3: validate vehicleId OR vehicleNumber
        if ((vehicleId == null || vehicleId <= 0) && (vehicleNumber == null || vehicleNumber.isBlank())) {
            throw new BadRequestException("Either vehicleId or vehicleNumber must be provided");
        }

        String normalizedRole = role != null ? role.toUpperCase().replace("ROLE_", "") : "";
        boolean isAdmin = "ADMIN".equals(normalizedRole);

        Vehicle vehicle = null;
        if (vehicleId != null && vehicleId > 0) {
            final Long targetVehicleId = vehicleId;
            vehicle = vehicleRepository.findById(targetVehicleId)
                    .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found with id: " + targetVehicleId));

            // Step 9: require vehicleId belongs to caller (admin excepted)
            if (!isAdmin) {
                String ownerEmail = vehicle.getUserEmail();
                if (ownerEmail == null || !ownerEmail.trim().equalsIgnoreCase(normalizedEmail)) {
                    logger.warn("[BookingService] Access denied: User {} tried to book vehicle {} owned by {}",
                            normalizedEmail, targetVehicleId, ownerEmail);
                    throw new AccessDeniedException("Vehicle with id " + targetVehicleId + " does not belong to your account");
                }
            }

            vehicleNumber = vehicle.getVehicleNumber() != null ? vehicle.getVehicleNumber().trim().toUpperCase() : vehicleNumber;
        } else if (vehicleNumber != null && !vehicleNumber.isBlank()) {
            // Find existing vehicle for caller by vehicleNumber if present
            List<Vehicle> userVehicles = vehicleRepository.findByUserEmailIgnoreCase(normalizedEmail);
            final String finalPlate = vehicleNumber;
            vehicle = userVehicles.stream()
                    .filter(v -> v.getVehicleNumber() != null && v.getVehicleNumber().trim().equalsIgnoreCase(finalPlate))
                    .findFirst()
                    .orElse(null);
            if (vehicle != null) {
                vehicleId = vehicle.getId();
            }
        }

        logger.info("[BookingService] Persisting booking for user: {}, role: {}, vehicleId: {}, vehicleNumber: {}", 
                normalizedEmail, role, vehicleId, vehicleNumber);

        if (dto.getDate() == null || dto.getDate().isBlank()) {
            throw new BadRequestException("Booking date is required");
        }

        if (repo.existsByVehicleNumberAndDate(vehicleNumber, dto.getDate())) {
            logger.warn("[BookingService] Duplicate booking detected for vehicle: {} on date: {}",
                    vehicleNumber, dto.getDate());
            throw new BadRequestException(
                    "Slot already booked for vehicle " + vehicleNumber + " on " + dto.getDate());
        }

        Booking booking = new Booking();
        booking.setUserEmail(normalizedEmail);
        booking.setVehicleId(vehicleId);
        booking.setVehicleNumber(vehicleNumber);

        // Step 11: include vehicle's name/make/model/year
        if (vehicle != null) {
            booking.setVehicleName(vehicle.getVehicleName());
            booking.setMake(vehicle.getMake());
            booking.setModel(vehicle.getModel());
            booking.setYear(vehicle.getYear());
        }

        booking.setServiceType(dto.getServiceType());
        booking.setDate(dto.getDate());
        booking.setCustomerName(dto.getCustomerName());
        booking.setCustomerPhone(dto.getCustomerPhone());
        booking.setTimeSlot(dto.getTimeSlot());
        booking.setCost(dto.getCost());
        booking.setTechnicianId(dto.getTechnicianId());
        booking.setTechnicianName(dto.getTechnicianName());

        if (dto.getStatus() != null && !dto.getStatus().isBlank()) {
            booking.setStatus(dto.getStatus());
        } else {
            booking.setStatus("Scheduled");
        }

        Booking savedBooking = repo.save(booking);
        logger.info("[BookingService] Booking saved with ID: {}", savedBooking.getId());
        return savedBooking;
    }

    public List<Booking> getAllBookings(String email, String role) {
        logger.info("[BookingService] Fetching bookings for email: {}, role: {}", email, role);
        List<Booking> bookings;
        if (role != null) {
            String normalizedRole = role.toUpperCase().replace("ROLE_", "");
            if ("ADMIN".equals(normalizedRole)) {
                bookings = repo.findAll();
            } else if ("TECHNICIAN".equals(normalizedRole)) {
                List<Booking> byTechName = repo.findByTechnicianName(email);
                if (!byTechName.isEmpty()) {
                    bookings = byTechName;
                } else {
                    bookings = email != null && !email.isBlank() ? repo.findByUserEmailIgnoreCase(email.trim().toLowerCase()) : java.util.Collections.emptyList();
                }
            } else if ("CUSTOMER".equals(normalizedRole) || "USER".equals(normalizedRole)) {
                bookings = email != null && !email.isBlank() ? repo.findByUserEmailIgnoreCase(email.trim().toLowerCase()) : java.util.Collections.emptyList();
            } else {
                bookings = email != null && !email.isBlank() ? repo.findByUserEmailIgnoreCase(email.trim().toLowerCase()) : java.util.Collections.emptyList();
            }
        } else if (email != null && !email.isBlank()) {
            bookings = repo.findByUserEmailIgnoreCase(email.trim().toLowerCase());
        } else {
            bookings = java.util.Collections.emptyList();
        }

        enrichBookingsWithVehicleDetails(bookings);
        return bookings;
    }

    public Booking getBookingById(Long id) {
        logger.info("[BookingService] Fetching booking with ID: {}", id);
        Booking booking = repo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + id));
        enrichBookingWithVehicleDetails(booking);
        return booking;
    }

    private void enrichBookingWithVehicleDetails(Booking booking) {
        if (booking == null) return;
        Vehicle vehicle = null;
        if (booking.getVehicleId() != null) {
            vehicle = vehicleRepository.findById(booking.getVehicleId()).orElse(null);
        }
        if (vehicle == null && booking.getVehicleNumber() != null && !booking.getVehicleNumber().isBlank()) {
            String plate = booking.getVehicleNumber().trim().toUpperCase();
            if (booking.getUserEmail() != null && !booking.getUserEmail().isBlank()) {
                List<Vehicle> userVehicles = vehicleRepository.findByUserEmailIgnoreCase(booking.getUserEmail().trim().toLowerCase());
                vehicle = userVehicles.stream()
                        .filter(v -> v.getVehicleNumber() != null && v.getVehicleNumber().trim().equalsIgnoreCase(plate))
                        .findFirst()
                        .orElse(null);
            }
            if (vehicle == null) {
                vehicle = vehicleRepository.findAll().stream()
                        .filter(v -> v.getVehicleNumber() != null && v.getVehicleNumber().trim().equalsIgnoreCase(plate))
                        .findFirst()
                        .orElse(null);
            }
        }

        if (vehicle != null) {
            if (booking.getVehicleName() == null || booking.getVehicleName().isBlank()) {
                booking.setVehicleName(vehicle.getVehicleName());
            }
            if (booking.getMake() == null || booking.getMake().isBlank()) {
                booking.setMake(vehicle.getMake());
            }
            if (booking.getModel() == null || booking.getModel().isBlank()) {
                booking.setModel(vehicle.getModel());
            }
            if (booking.getYear() == null) {
                booking.setYear(vehicle.getYear());
            }
            if (booking.getVehicleId() == null) {
                booking.setVehicleId(vehicle.getId());
            }
        }
    }

    private void enrichBookingsWithVehicleDetails(List<Booking> bookings) {
        if (bookings == null) return;
        for (Booking b : bookings) {
            enrichBookingWithVehicleDetails(b);
        }
    }

    public List<Booking> getAllBookings() {
        return getAllBookings(null, "ADMIN");
    }


    public Booking updateBooking(Long id, BookingRequestDTO dto) {
        logger.info("[BookingService] Updating booking with ID: {}", id);

        Booking existing = repo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + id));

        if (dto.getVehicleNumber() != null) existing.setVehicleNumber(dto.getVehicleNumber());
        if (dto.getServiceType() != null) existing.setServiceType(dto.getServiceType());
        if (dto.getDate() != null) existing.setDate(dto.getDate());
        if (dto.getCustomerName() != null) existing.setCustomerName(dto.getCustomerName());
        if (dto.getCustomerPhone() != null) existing.setCustomerPhone(dto.getCustomerPhone());
        if (dto.getTimeSlot() != null) existing.setTimeSlot(dto.getTimeSlot());
        if (dto.getCost() != null) existing.setCost(dto.getCost());
        if (dto.getTechnicianId() != null) existing.setTechnicianId(dto.getTechnicianId());
        if (dto.getTechnicianName() != null) existing.setTechnicianName(dto.getTechnicianName());
        if (dto.getStatus() != null) existing.setStatus(dto.getStatus());

        Booking updated = repo.save(existing);
        logger.info("[BookingService] Booking ID: {} updated successfully", id);
        return updated;
    }

    public void deleteBooking(Long id) {
        logger.info("[BookingService] Deleting booking with ID: {}", id);

        Booking existing = repo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + id));

        try {
            var bills = billingClient.getBillsByBookingId(existing.getId(), null);
            if (bills != null) {
                for (var bill : bills) {
                    Object billIdObj = bill.get("billId");
                    if (billIdObj != null) {
                        Long billId = Long.valueOf(billIdObj.toString());
                        billingClient.updateBillStatus(billId, "CANCELLED", null);
                    }
                }
            }
        } catch (Exception e) {
            logger.warn(
                    "[BookingService] Could not update bill status synchronously for cancelled booking ID {}: {}",
                    id, e.getMessage());
        }

        repo.deleteById(id);
        logger.info("[BookingService] Booking ID: {} deleted successfully", id);
    }

    public Booking completeBooking(Long id, String jwtToken) {
        logger.info("[BookingService] Completing booking with ID: {}", id);

        Booking existing = repo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + id));

        if ("COMPLETED".equalsIgnoreCase(existing.getStatus()) || "Completed".equalsIgnoreCase(existing.getStatus())) {
            throw new BadRequestException("Booking with id: " + id + " is already completed");
        }

        existing.setStatus("Completed");
        Booking completedBooking = repo.save(existing);
        logger.info("[BookingService] Booking ID: {} status set to Completed", id);

        Map<String, Object> recordPayload = new HashMap<>();
        recordPayload.put("bookingId", completedBooking.getId());
        recordPayload.put("vehicleId", 101L);
        recordPayload.put("serviceDetails", "Service history entry for " + completedBooking.getServiceType());
        recordPayload.put("workPerformed", "Performed " + completedBooking.getServiceType());
        recordPayload.put("partsUsed", "Standard service parts");
        recordPayload.put("serviceDate", completedBooking.getDate() != null ? completedBooking.getDate().toString()
                : LocalDate.now().toString());
        recordPayload.put("status", "Completed");
        if (completedBooking.getTechnicianId() != null) recordPayload.put("technicianId", completedBooking.getTechnicianId());
        if (completedBooking.getTechnicianName() != null) recordPayload.put("technicianName", completedBooking.getTechnicianName());

        try {
            logger.info("[BookingService] Triggering POST /api/records on servicerecordservice for booking ID: {}",
                    completedBooking.getId());
            recordClient.createRecord(recordPayload, jwtToken);
        } catch (ServiceUnavailableException e) {
            logger.error("[BookingService] Downstream servicerecordservice unavailable for booking ID {}: {}", id, e.getMessage());
            throw e;
        } catch (Exception e) {
            logger.error("[BookingService] Downstream call to servicerecordservice failed for booking ID {}: {}", id,
                    e.getMessage(), e);
            throw new ServiceUnavailableException(
                    "Booking completed, but downstream service record creation failed: " + e.getMessage());
        }

        return completedBooking;
    }

    public Booking completeBooking(Long id) {
        return completeBooking(id, null);
    }
}