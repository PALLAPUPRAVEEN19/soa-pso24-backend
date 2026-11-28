package soa.service;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import soa.client.AuthClient;
import soa.client.RecordClient;
import soa.client.BillingClient;
import soa.dto.AvailabilityResponseDTO;
import soa.dto.BookingRequestDTO;
import soa.dto.SlotAvailabilityDTO;
import soa.dto.SlotSuggestionDTO;
import soa.dto.TechnicianInfoDTO;
import soa.entity.Booking;
import soa.exception.BadRequestException;
import soa.exception.ConflictException;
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
    private final AuthClient authClient;

    @Value("${garage.bays:3}")
    private int totalBays = 3;

    @Value("#{'${garage.slots:08:30 AM,10:00 AM,01:30 PM,03:30 PM}'.split(',')}")
    private List<String> configuredSlots = List.of("08:30 AM", "10:00 AM", "01:30 PM", "03:30 PM");

    public BookingService(BookingRepository repo,
            VehicleRepository vehicleRepository,
            RecordClient recordClient, BillingClient billingClient) {
        this(repo, vehicleRepository, recordClient, billingClient, null);
    }

    @Autowired
    public BookingService(BookingRepository repo,
            VehicleRepository vehicleRepository,
            RecordClient recordClient, BillingClient billingClient, AuthClient authClient) {
        this.repo = repo;
        this.vehicleRepository = vehicleRepository;
        this.recordClient = recordClient;
        this.billingClient = billingClient;
        this.authClient = authClient;
    }

    public AvailabilityResponseDTO getAvailability(String dateStr) {
        LocalDate parsedDate = parseAndValidateFutureOrTodayDate(dateStr);
        String normalizedDate = parsedDate.toString();

        List<Booking> activeOnDate = repo.findActiveByDate(normalizedDate);
        Map<String, Long> bookedBySlot = activeOnDate.stream()
                .filter(b -> b.getTimeSlot() != null)
                .collect(Collectors.groupingBy(b -> b.getTimeSlot().trim(), Collectors.counting()));

        List<SlotAvailabilityDTO> slots = new ArrayList<>();
        for (String rawSlot : configuredSlots) {
            String slot = rawSlot.trim();
            long booked = bookedBySlot.getOrDefault(slot, 0L);
            long free = Math.max(0L, totalBays - booked);
            slots.add(new SlotAvailabilityDTO(slot, totalBays, booked, free, free > 0));
        }
        return new AvailabilityResponseDTO(normalizedDate, slots);
    }

    public Booking createBooking(String email, BookingRequestDTO dto) {
        return createBooking(email, null, dto, null);
    }

    public Booking createBooking(String email, String role, BookingRequestDTO dto) {
        return createBooking(email, role, dto, null);
    }

    @Transactional
    public Booking createBooking(String email, String role, BookingRequestDTO dto, String jwtToken) {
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
        LocalDate parsedDate = parseAndValidateFutureOrTodayDate(dto.getDate());
        String normalizedDate = parsedDate.toString();

        if (repo.existsByVehicleNumberAndDate(vehicleNumber, normalizedDate)) {
            logger.warn("[BookingService] Duplicate booking detected for vehicle: {} on date: {}",
                    vehicleNumber, normalizedDate);
            throw new BadRequestException(
                    "Slot already booked for vehicle " + vehicleNumber + " on " + normalizedDate);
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

        String timeSlot = dto.getTimeSlot() != null ? dto.getTimeSlot().trim() : null;
        booking.setServiceType(dto.getServiceType());
        booking.setDate(normalizedDate);
        booking.setCustomerName(dto.getCustomerName());
        booking.setCustomerPhone(dto.getCustomerPhone());
        booking.setTimeSlot(timeSlot);
        booking.setCost(dto.getCost());
        booking.setTechnicianId(dto.getTechnicianId());
        booking.setTechnicianName(dto.getTechnicianName());

        if (timeSlot != null && !timeSlot.isBlank()) {
            validateCapacityAndAssignTechnician(booking, normalizedDate, timeSlot, null, jwtToken,
                    dto.getTechnicianId(), dto.getTechnicianName());
        }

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
        return updateBooking(id, dto, null);
    }

    @Transactional
    public Booking updateBooking(Long id, BookingRequestDTO dto, String jwtToken) {
        logger.info("[BookingService] Updating booking with ID: {}", id);

        Booking existing = repo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + id));

        String targetDate = dto.getDate() != null ? dto.getDate() : existing.getDate();
        LocalDate parsedDate = parseAndValidateFutureOrTodayDate(targetDate);
        String normalizedDate = parsedDate.toString();

        String targetSlot = dto.getTimeSlot() != null ? dto.getTimeSlot().trim() : existing.getTimeSlot();
        String targetVehicleNumber = dto.getVehicleNumber() != null
                ? dto.getVehicleNumber().trim().toUpperCase()
                : existing.getVehicleNumber();

        if (targetVehicleNumber != null && repo.existsByVehicleNumberAndDateAndIdNot(targetVehicleNumber, normalizedDate, id)) {
            throw new BadRequestException(
                    "Slot already booked for vehicle " + targetVehicleNumber + " on " + normalizedDate);
        }

        Long targetTechId = dto.getTechnicianId() != null ? dto.getTechnicianId() : existing.getTechnicianId();
        String targetTechName = (dto.getTechnicianName() != null && !dto.getTechnicianName().isBlank())
                ? dto.getTechnicianName().trim()
                : existing.getTechnicianName();

        if (dto.getVehicleNumber() != null) existing.setVehicleNumber(targetVehicleNumber);
        if (dto.getServiceType() != null) existing.setServiceType(dto.getServiceType());
        if (dto.getDate() != null) existing.setDate(normalizedDate);
        if (dto.getCustomerName() != null) existing.setCustomerName(dto.getCustomerName());
        if (dto.getCustomerPhone() != null) existing.setCustomerPhone(dto.getCustomerPhone());
        if (dto.getTimeSlot() != null) existing.setTimeSlot(targetSlot);
        if (dto.getCost() != null) existing.setCost(dto.getCost());
        if (dto.getTechnicianId() != null) existing.setTechnicianId(dto.getTechnicianId());
        if (dto.getTechnicianName() != null) existing.setTechnicianName(dto.getTechnicianName());
        if (dto.getStatus() != null) existing.setStatus(dto.getStatus());

        if (targetSlot != null && !targetSlot.isBlank()) {
            validateCapacityAndAssignTechnician(existing, normalizedDate, targetSlot, id, jwtToken,
                    targetTechId, targetTechName);
        }

        Booking updated = repo.save(existing);
        logger.info("[BookingService] Booking ID: {} updated successfully", id);
        return updated;
    }

    private LocalDate parseAndValidateFutureOrTodayDate(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) {
            throw new BadRequestException("Date is required (YYYY-MM-DD)");
        }
        LocalDate parsed;
        try {
            parsed = LocalDate.parse(dateStr.trim());
        } catch (DateTimeParseException e) {
            throw new BadRequestException("Invalid date format. Expected YYYY-MM-DD");
        }
        if (parsed.isBefore(LocalDate.now())) {
            throw new BadRequestException("Past dates are not allowed: " + parsed);
        }
        return parsed;
    }

    private void validateCapacityAndAssignTechnician(Booking booking, String date, String timeSlot,
                                                     Long excludeId, String jwtToken,
                                                     Long requestedTechId, String requestedTechName) {
        repo.acquireSlotLock(date + "|" + timeSlot);

        long booked = (excludeId == null)
                ? repo.countActiveByDateAndTimeSlot(date, timeSlot)
                : repo.countActiveByDateAndTimeSlotExcludingId(date, timeSlot, excludeId);

        if (booked >= totalBays) {
            List<SlotSuggestionDTO> suggestions = findNextFreeSlots(LocalDate.parse(date), timeSlot, excludeId);
            throw new ConflictException(
                    "No bays available for " + date + " at " + timeSlot + ". Next available slots are attached.",
                    Map.of("suggestedSlots", suggestions));
        }

        boolean hasTechId = requestedTechId != null;
        boolean hasTechName = requestedTechName != null && !requestedTechName.isBlank();

        if (hasTechId || hasTechName) {
            boolean techConflict;
            if (hasTechId) {
                techConflict = (excludeId == null)
                        ? repo.existsActiveByDateAndTimeSlotAndTechnicianId(date, timeSlot, requestedTechId)
                        : repo.existsActiveByDateAndTimeSlotAndTechnicianIdExcludingId(date, timeSlot, requestedTechId, excludeId);
            } else {
                techConflict = (excludeId == null)
                        ? repo.existsActiveByDateAndTimeSlotAndTechnicianName(date, timeSlot, requestedTechName.trim())
                        : repo.existsActiveByDateAndTimeSlotAndTechnicianNameExcludingId(date, timeSlot, requestedTechName.trim(), excludeId);
            }
            if (techConflict) {
                throw new ConflictException("Technician is already booked for " + date + " at " + timeSlot);
            }
        } else {
            autoAssignTechnician(booking, date, timeSlot, excludeId, jwtToken);
        }
    }

    private void autoAssignTechnician(Booking booking, String date, String timeSlot, Long excludeId, String jwtToken) {
        if (authClient == null) {
            logger.warn("[BookingService] AuthClient not configured; leaving booking unassigned");
            return;
        }
        List<TechnicianInfoDTO> technicians = authClient.getTechnicians(jwtToken);
        if (technicians == null) {
            logger.warn("[BookingService] authservice unavailable; leaving booking unassigned for {} {}", date, timeSlot);
            return;
        }
        if (technicians.isEmpty()) {
            logger.warn("[BookingService] No technicians returned by authservice; leaving booking unassigned");
            return;
        }

        List<Booking> activeOnDate = repo.findActiveByDate(date).stream()
                .filter(b -> excludeId == null || !excludeId.equals(b.getId()))
                .toList();

        Set<Long> busyTechIds = activeOnDate.stream()
                .filter(b -> b.getTimeSlot() != null && b.getTimeSlot().trim().equalsIgnoreCase(timeSlot))
                .map(Booking::getTechnicianId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());

        Map<Long, Long> dailyLoadByTechId = activeOnDate.stream()
                .filter(b -> b.getTechnicianId() != null)
                .collect(Collectors.groupingBy(Booking::getTechnicianId, Collectors.counting()));

        TechnicianInfoDTO chosen = technicians.stream()
                .filter(t -> t.getId() != null && !busyTechIds.contains(t.getId()))
                .min(Comparator
                        .comparingLong((TechnicianInfoDTO t) -> dailyLoadByTechId.getOrDefault(t.getId(), 0L))
                        .thenComparingLong(TechnicianInfoDTO::getId))
                .orElse(null);

        if (chosen == null) {
            throw new ConflictException("No technicians available for " + date + " at " + timeSlot);
        }

        booking.setTechnicianId(chosen.getId());
        String name = (chosen.getFullName() != null && !chosen.getFullName().isBlank())
                ? chosen.getFullName()
                : chosen.getEmail();
        booking.setTechnicianName(name);
    }

    private List<SlotSuggestionDTO> findNextFreeSlots(LocalDate startDate, String fullSlot, Long excludeId) {
        List<SlotSuggestionDTO> suggestions = new ArrayList<>();
        for (int dayOffset = 0; dayOffset <= 30 && suggestions.size() < 3; dayOffset++) {
            LocalDate candidateDate = startDate.plusDays(dayOffset);
            String dateStr = candidateDate.toString();
            List<Booking> active = repo.findActiveByDate(dateStr);
            Map<String, Long> counts = active.stream()
                    .filter(b -> excludeId == null || !excludeId.equals(b.getId()))
                    .filter(b -> b.getTimeSlot() != null)
                    .collect(Collectors.groupingBy(b -> b.getTimeSlot().trim(), Collectors.counting()));

            for (String rawSlot : configuredSlots) {
                String slot = rawSlot.trim();
                if (dayOffset == 0 && slot.equalsIgnoreCase(fullSlot)) {
                    continue;
                }
                long booked = counts.getOrDefault(slot, 0L);
                long free = totalBays - booked;
                if (free > 0) {
                    suggestions.add(new SlotSuggestionDTO(dateStr, slot, free));
                    if (suggestions.size() == 3) {
                        break;
                    }
                }
            }
        }
        return suggestions;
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