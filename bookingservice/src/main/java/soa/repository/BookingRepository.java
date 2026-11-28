package soa.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import soa.entity.Booking;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    boolean existsByVehicleNumberAndDate(String vehicleNumber, String date);

    boolean existsByVehicleNumberAndDateAndIdNot(String vehicleNumber, String date, Long id);

    List<Booking> findByUserEmail(String userEmail);

    List<Booking> findByUserEmailIgnoreCase(String userEmail);

    List<Booking> findByTechnicianId(Long technicianId);

    List<Booking> findByTechnicianName(String technicianName);

    @Query(value = "SELECT pg_advisory_xact_lock(hashtext(:slotKey))", nativeQuery = true)
    void acquireSlotLock(@Param("slotKey") String slotKey);

    @Query("SELECT COUNT(b) FROM Booking b WHERE b.date = :date AND b.timeSlot = :timeSlot AND (b.status IS NULL OR UPPER(b.status) <> 'CANCELLED')")
    long countActiveByDateAndTimeSlot(@Param("date") String date, @Param("timeSlot") String timeSlot);

    @Query("SELECT COUNT(b) FROM Booking b WHERE b.date = :date AND b.timeSlot = :timeSlot AND b.id <> :excludeId AND (b.status IS NULL OR UPPER(b.status) <> 'CANCELLED')")
    long countActiveByDateAndTimeSlotExcludingId(@Param("date") String date, @Param("timeSlot") String timeSlot, @Param("excludeId") Long excludeId);

    @Query("SELECT COUNT(b) > 0 FROM Booking b WHERE b.date = :date AND b.timeSlot = :timeSlot AND b.technicianId = :technicianId AND (b.status IS NULL OR UPPER(b.status) <> 'CANCELLED')")
    boolean existsActiveByDateAndTimeSlotAndTechnicianId(@Param("date") String date, @Param("timeSlot") String timeSlot, @Param("technicianId") Long technicianId);

    @Query("SELECT COUNT(b) > 0 FROM Booking b WHERE b.date = :date AND b.timeSlot = :timeSlot AND b.technicianId = :technicianId AND b.id <> :excludeId AND (b.status IS NULL OR UPPER(b.status) <> 'CANCELLED')")
    boolean existsActiveByDateAndTimeSlotAndTechnicianIdExcludingId(@Param("date") String date, @Param("timeSlot") String timeSlot, @Param("technicianId") Long technicianId, @Param("excludeId") Long excludeId);

    @Query("SELECT COUNT(b) > 0 FROM Booking b WHERE b.date = :date AND b.timeSlot = :timeSlot AND LOWER(b.technicianName) = LOWER(:technicianName) AND (b.status IS NULL OR UPPER(b.status) <> 'CANCELLED')")
    boolean existsActiveByDateAndTimeSlotAndTechnicianName(@Param("date") String date, @Param("timeSlot") String timeSlot, @Param("technicianName") String technicianName);

    @Query("SELECT COUNT(b) > 0 FROM Booking b WHERE b.date = :date AND b.timeSlot = :timeSlot AND LOWER(b.technicianName) = LOWER(:technicianName) AND b.id <> :excludeId AND (b.status IS NULL OR UPPER(b.status) <> 'CANCELLED')")
    boolean existsActiveByDateAndTimeSlotAndTechnicianNameExcludingId(@Param("date") String date, @Param("timeSlot") String timeSlot, @Param("technicianName") String technicianName, @Param("excludeId") Long excludeId);

    @Query("SELECT b FROM Booking b WHERE b.date = :date AND (b.status IS NULL OR UPPER(b.status) <> 'CANCELLED')")
    List<Booking> findActiveByDate(@Param("date") String date);
}
