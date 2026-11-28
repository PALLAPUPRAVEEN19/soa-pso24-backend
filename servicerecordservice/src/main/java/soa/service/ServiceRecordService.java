package soa.service;

import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import soa.client.BillingClient;
import soa.dto.ServiceRecordDTO;
import soa.entity.ServiceRecord;
import soa.exception.BadRequestException;
import soa.exception.ResourceNotFoundException;
import soa.exception.ServiceUnavailableException;
import soa.repository.ServiceRecordRepository;

@Service
public class ServiceRecordService {

    private static final Logger logger = LoggerFactory.getLogger(ServiceRecordService.class);

    private final ServiceRecordRepository repository;
    private final BillingClient billingClient;
    private final soa.client.BookingClient bookingClient;

    @org.springframework.beans.factory.annotation.Autowired
    public ServiceRecordService(ServiceRecordRepository repository, BillingClient billingClient, soa.client.BookingClient bookingClient) {
        this.repository = repository;
        this.billingClient = billingClient;
        this.bookingClient = bookingClient;
    }

    public ServiceRecordService(ServiceRecordRepository repository, BillingClient billingClient) {
        this(repository, billingClient, null);
    }

    public ServiceRecord createRecord(ServiceRecordDTO dto, String jwtToken) {
        logger.info("Creating service record for vehicle ID: {}, booking ID: {}", dto.getVehicleId(), dto.getBookingId());

        ServiceRecord record = new ServiceRecord();
        record.setVehicleId(dto.getVehicleId());
        record.setBookingId(dto.getBookingId());
        record.setTechnicianId(dto.getTechnicianId());
        record.setWorkPerformed(dto.getWorkPerformed());
        record.setPartsUsed(dto.getPartsUsed());
        record.setServiceDetails(dto.getServiceDetails() != null ? dto.getServiceDetails() : dto.getWorkPerformed());
        record.setServiceDate(dto.getServiceDate() != null ? dto.getServiceDate() : LocalDate.now());
        record.setTechnicianName(dto.getTechnicianName());
        record.setStatus(dto.getStatus() != null ? dto.getStatus() : "PENDING");
        record.setMileage(dto.getMileage());

        ServiceRecord saved = repository.save(record);
        logger.info("Service record saved with ID: {}", saved.getRecordId());

        try {
            logger.info("Triggering downstream invoice generation for serviceRecordId: {}", saved.getRecordId());
            billingClient.generateInvoice(saved.getRecordId(), jwtToken);
        } catch (ServiceUnavailableException ex) {
            logger.error("Failed to generate invoice for serviceRecordId {}: {}", saved.getRecordId(), ex.getMessage());
            throw ex;
        } catch (Exception ex) {
            logger.error("Failed to generate invoice for serviceRecordId {}: {}", saved.getRecordId(), ex.getMessage(), ex);
            throw new ServiceUnavailableException("Service record created, but downstream invoice generation failed: " + ex.getMessage());
        }

        return saved;
    }

    public ServiceRecord createRecord(ServiceRecordDTO dto) {
        return createRecord(dto, null);
    }

    public List<ServiceRecord> getAllRecords(String email, String role, String jwtToken) {
        logger.info("Fetching service records for email: {}, role: {}", email, role);
        if (role != null) {
            String normalizedRole = role.toUpperCase().replace("ROLE_", "");
            if ("ADMIN".equals(normalizedRole)) {
                return repository.findAll();
            } else if ("TECHNICIAN".equals(normalizedRole)) {
                List<ServiceRecord> byTechName = repository.findByTechnicianName(email);
                if (!byTechName.isEmpty()) {
                    return byTechName;
                }
                return repository.findAll();
            } else if ("CUSTOMER".equals(normalizedRole) || "USER".equals(normalizedRole)) {
                if (bookingClient != null && jwtToken != null) {
                    List<java.util.Map<String, Object>> userBookings = bookingClient.getUserBookings(jwtToken);
                    List<Long> bookingIds = userBookings.stream()
                            .map(b -> b.get("id"))
                            .filter(id -> id != null)
                            .map(id -> Long.valueOf(id.toString()))
                            .toList();
                    if (!bookingIds.isEmpty()) {
                        return repository.findByBookingIdIn(bookingIds);
                    }
                    return java.util.Collections.emptyList();
                }
                return java.util.Collections.emptyList();
            }
        }
        return repository.findAll();
    }

    public List<ServiceRecord> getAllRecords() {
        return getAllRecords(null, "ADMIN", null);
    }


    public ServiceRecord getRecordById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Service record not found with id: " + id));
    }

    public List<ServiceRecord> getRecordsByVehicleId(Long vehicleId) {
        return repository.findByVehicleId(vehicleId);
    }

    public ServiceRecord updateRecord(Long id, ServiceRecordDTO dto) {
        logger.info("Updating service record ID: {}", id);

        ServiceRecord existing = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Service record not found with id: " + id));

        if (dto.getBookingId() != null) existing.setBookingId(dto.getBookingId());
        if (dto.getVehicleId() != null) existing.setVehicleId(dto.getVehicleId());
        if (dto.getTechnicianId() != null) existing.setTechnicianId(dto.getTechnicianId());
        if (dto.getWorkPerformed() != null) existing.setWorkPerformed(dto.getWorkPerformed());
        if (dto.getPartsUsed() != null) existing.setPartsUsed(dto.getPartsUsed());
        if (dto.getServiceDetails() != null) existing.setServiceDetails(dto.getServiceDetails());
        if (dto.getServiceDate() != null) existing.setServiceDate(dto.getServiceDate());
        if (dto.getTechnicianName() != null) existing.setTechnicianName(dto.getTechnicianName());
        if (dto.getStatus() != null) existing.setStatus(dto.getStatus());
        if (dto.getMileage() != null) existing.setMileage(dto.getMileage());

        return repository.save(existing);
    }

    public void deleteRecord(Long id) {
        logger.info("Deleting service record ID: {}", id);

        ServiceRecord existing = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Service record not found with id: " + id));

        repository.delete(existing);
        logger.info("Record ID: {} deleted successfully", id);
    }
}