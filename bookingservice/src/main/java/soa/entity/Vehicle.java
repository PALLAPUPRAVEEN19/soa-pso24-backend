package soa.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

@Entity
@Table(name = "vehicles", indexes = {
    @Index(name = "idx_vehicles_user_email", columnList = "user_email")
}, uniqueConstraints = {
    @UniqueConstraint(name = "uk_vehicles_email_plate", columnNames = {"user_email", "vehicle_number"})
})
public class Vehicle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_email")
    private String userEmail;

    @NotBlank(message = "Vehicle name is required")
    @Column(name = "vehicle_name")
    private String vehicleName;

    @NotBlank(message = "Vehicle number is required")
    @Column(name = "vehicle_number")
    private String vehicleNumber;

    @Column(name = "make")
    private String make;

    @Column(name = "model")
    private String model;

    @Positive(message = "Year must be positive")
    @Column(name = "year")
    private Integer year;

    public Vehicle() {}

    public Vehicle(Long id, String userEmail, String vehicleName, String vehicleNumber, String make, String model, Integer year) {
        this.id = id;
        this.userEmail = userEmail;
        this.vehicleName = vehicleName;
        this.vehicleNumber = vehicleNumber;
        this.make = make;
        this.model = model;
        this.year = year;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUserEmail() {
        return userEmail;
    }

    public void setUserEmail(String userEmail) {
        this.userEmail = userEmail;
    }

    public String getVehicleName() {
        return vehicleName;
    }

    public void setVehicleName(String vehicleName) {
        this.vehicleName = vehicleName;
    }

    public String getVehicleNumber() {
        return vehicleNumber;
    }

    public void setVehicleNumber(String vehicleNumber) {
        this.vehicleNumber = vehicleNumber;
    }

    public String getMake() {
        return make;
    }

    public void setMake(String make) {
        this.make = make;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public Integer getYear() {
        return year;
    }

    public void setYear(Integer year) {
        this.year = year;
    }
}
