package soa.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import soa.entity.Booking;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    boolean existsByVehicleNumberAndDate(String vehicleNumber, String date);

    List<Booking> findByUserEmail(String userEmail);

    List<Booking> findByUserEmailIgnoreCase(String userEmail);

    List<Booking> findByTechnicianId(Long technicianId);

    List<Booking> findByTechnicianName(String technicianName);
}