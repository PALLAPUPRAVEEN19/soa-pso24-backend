package soa.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import soa.entity.Vehicle;

@Repository
public interface VehicleRepository extends JpaRepository<Vehicle, Long> {
    List<Vehicle> findByUserEmail(String userEmail);
    List<Vehicle> findByUserEmailIgnoreCase(String userEmail);
    boolean existsByVehicleNumberAndUserEmail(String vehicleNumber, String userEmail);
    boolean existsByVehicleNumberAndUserEmailIgnoreCase(String vehicleNumber, String userEmail);
}

