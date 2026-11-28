package soa.dto;

import java.time.LocalDate;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class ServiceRecordDTO {

    @NotNull(message = "Vehicle ID is required")
    private Long vehicleId;

    private Long bookingId;
    private Long technicianId;

    @NotBlank(message = "Work performed is required")
    private String workPerformed;
    private String partsUsed;
    private String serviceDetails;
    private LocalDate serviceDate;
    private String technicianName;
    private String status;
    private String mileage;

    public ServiceRecordDTO() {}

    public Long getVehicleId() { return vehicleId; }
    public void setVehicleId(Long vehicleId) { this.vehicleId = vehicleId; }

    public Long getBookingId() { return bookingId; }
    public void setBookingId(Long bookingId) { this.bookingId = bookingId; }

    public Long getTechnicianId() { return technicianId; }
    public void setTechnicianId(Long technicianId) { this.technicianId = technicianId; }

    public String getWorkPerformed() { return workPerformed; }
    public void setWorkPerformed(String workPerformed) { this.workPerformed = workPerformed; }

    public String getPartsUsed() { return partsUsed; }
    public void setPartsUsed(String partsUsed) { this.partsUsed = partsUsed; }

    public String getServiceDetails() { return serviceDetails; }
    public void setServiceDetails(String serviceDetails) { this.serviceDetails = serviceDetails; }

    public LocalDate getServiceDate() { return serviceDate; }
    public void setServiceDate(LocalDate serviceDate) { this.serviceDate = serviceDate; }

    public String getTechnicianName() { return technicianName; }
    public void setTechnicianName(String technicianName) { this.technicianName = technicianName; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getMileage() { return mileage; }
    public void setMileage(String mileage) { this.mileage = mileage; }
}