package soa.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import soa.client.AuthClient;
import soa.client.BillingClient;
import soa.client.RecordClient;
import soa.dto.AvailabilityResponseDTO;
import soa.dto.BookingRequestDTO;
import soa.dto.SlotAvailabilityDTO;
import soa.dto.SlotSuggestionDTO;
import soa.dto.TechnicianInfoDTO;
import soa.entity.Booking;
import soa.exception.BadRequestException;
import soa.exception.ConflictException;
import soa.repository.BookingRepository;
import soa.repository.VehicleRepository;

@ExtendWith(MockitoExtension.class)
public class SmartBaySchedulingTest {

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private VehicleRepository vehicleRepository;

    @Mock
    private RecordClient recordClient;

    @Mock
    private BillingClient billingClient;

    @Mock
    private AuthClient authClient;

    private BookingService bookingService;
    private String futureDate;
    private String nextDate;

    @BeforeEach
    void setUp() {
        bookingService = new BookingService(bookingRepository, vehicleRepository, recordClient, billingClient, authClient);
        futureDate = LocalDate.now().plusDays(1).toString();
        nextDate = LocalDate.now().plusDays(2).toString();
    }

    private BookingRequestDTO baseRequest(String vehicleNumber, String date, String timeSlot) {
        BookingRequestDTO dto = new BookingRequestDTO();
        dto.setVehicleNumber(vehicleNumber);
        dto.setServiceType("Oil Change");
        dto.setDate(date);
        dto.setTimeSlot(timeSlot);
        dto.setCost(100.0);
        return dto;
    }

    @Test
    void testCapacityReached_ThrowsConflictWithNextThreeFreeSlots() {
        BookingRequestDTO dto = baseRequest("KA-01-1111", futureDate, "08:30 AM");

        when(bookingRepository.existsByVehicleNumberAndDate("KA-01-1111", futureDate)).thenReturn(false);
        when(bookingRepository.countActiveByDateAndTimeSlot(futureDate, "08:30 AM")).thenReturn(3L);

        // Same day: 10:00 AM full (3), 01:30 PM has 1 booked (2 free), 03:30 PM has 0 booked (3 free)
        Booking b1 = new Booking(); b1.setTimeSlot("10:00 AM");
        Booking b2 = new Booking(); b2.setTimeSlot("10:00 AM");
        Booking b3 = new Booking(); b3.setTimeSlot("10:00 AM");
        Booking b4 = new Booking(); b4.setTimeSlot("01:30 PM");
        when(bookingRepository.findActiveByDate(futureDate)).thenReturn(List.of(b1, b2, b3, b4));
        // Following day has all slots free -> 3rd suggestion comes from nextDate 08:30 AM
        when(bookingRepository.findActiveByDate(nextDate)).thenReturn(List.of());

        ConflictException ex = assertThrows(ConflictException.class,
                () -> bookingService.createBooking("cust@example.com", "ROLE_CUSTOMER", dto, "jwt"));

        assertTrue(ex.getMessage().contains("No bays available"));
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) ex.getData();
        assertNotNull(data);
        @SuppressWarnings("unchecked")
        List<SlotSuggestionDTO> suggestions = (List<SlotSuggestionDTO>) data.get("suggestedSlots");
        assertEquals(3, suggestions.size());
        assertEquals(futureDate, suggestions.get(0).getDate());
        assertEquals("01:30 PM", suggestions.get(0).getTimeSlot());
        assertEquals(2L, suggestions.get(0).getFreeBays());
        assertEquals(futureDate, suggestions.get(1).getDate());
        assertEquals("03:30 PM", suggestions.get(1).getTimeSlot());
        assertEquals(nextDate, suggestions.get(2).getDate());
        assertEquals("08:30 AM", suggestions.get(2).getTimeSlot());
    }

    @Test
    void testTechnicianDoubleBooking_ThrowsConflict() {
        BookingRequestDTO dto = baseRequest("KA-01-2222", futureDate, "10:00 AM");
        dto.setTechnicianId(42L);
        dto.setTechnicianName("Rajesh Kumar");

        when(bookingRepository.existsByVehicleNumberAndDate("KA-01-2222", futureDate)).thenReturn(false);
        when(bookingRepository.countActiveByDateAndTimeSlot(futureDate, "10:00 AM")).thenReturn(1L);
        when(bookingRepository.existsActiveByDateAndTimeSlotAndTechnicianId(futureDate, "10:00 AM", 42L)).thenReturn(true);

        ConflictException ex = assertThrows(ConflictException.class,
                () -> bookingService.createBooking("cust@example.com", "ROLE_CUSTOMER", dto, "jwt"));
        assertTrue(ex.getMessage().contains("Technician is already booked"));
    }

    @Test
    void testAutoAssignTechnician_LeastLoadedAndTieBreakByLowestId() {
        BookingRequestDTO dto = baseRequest("KA-01-3333", futureDate, "10:00 AM");

        TechnicianInfoDTO tech10 = new TechnicianInfoDTO(10L, "t10@test.com", "Tech Ten", "5");
        TechnicianInfoDTO tech5 = new TechnicianInfoDTO(5L, "t5@test.com", "Tech Five", "5");
        TechnicianInfoDTO tech20 = new TechnicianInfoDTO(20L, "t20@test.com", "Tech Twenty", "5");

        // tech20 already has 1 booking on futureDate at 08:30 AM; tech10 and tech5 have 0 bookings -> tie-break picks id 5
        Booking earlier = new Booking();
        earlier.setId(99L);
        earlier.setTimeSlot("08:30 AM");
        earlier.setTechnicianId(20L);

        when(bookingRepository.existsByVehicleNumberAndDate("KA-01-3333", futureDate)).thenReturn(false);
        when(bookingRepository.countActiveByDateAndTimeSlot(futureDate, "10:00 AM")).thenReturn(0L);
        when(authClient.getTechnicians("jwt")).thenReturn(List.of(tech10, tech5, tech20));
        when(bookingRepository.findActiveByDate(futureDate)).thenReturn(List.of(earlier));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        Booking created = bookingService.createBooking("cust@example.com", "ROLE_CUSTOMER", dto, "jwt");
        assertEquals(5L, created.getTechnicianId());
        assertEquals("Tech Five", created.getTechnicianName());
    }

    @Test
    void testPastDate_ThrowsBadRequestInAvailabilityAndCreate() {
        String past = LocalDate.now().minusDays(1).toString();
        assertThrows(BadRequestException.class, () -> bookingService.getAvailability(past));
        assertThrows(BadRequestException.class, () -> bookingService.getAvailability("not-a-date"));

        BookingRequestDTO dto = baseRequest("KA-01-4444", past, "10:00 AM");
        assertThrows(BadRequestException.class,
                () -> bookingService.createBooking("cust@example.com", "ROLE_CUSTOMER", dto, "jwt"));
    }

    @Test
    void testReschedule_ExcludesSelfFromCounts() {
        Booking existing = new Booking();
        existing.setId(50L);
        existing.setVehicleNumber("KA-01-5555");
        existing.setDate(futureDate);
        existing.setTimeSlot("10:00 AM");
        existing.setTechnicianId(42L);
        existing.setTechnicianName("Rajesh Kumar");

        BookingRequestDTO dto = baseRequest("KA-01-5555", futureDate, "10:00 AM");
        dto.setServiceType("Brake Service");

        when(bookingRepository.findById(50L)).thenReturn(Optional.of(existing));
        when(bookingRepository.existsByVehicleNumberAndDateAndIdNot("KA-01-5555", futureDate, 50L)).thenReturn(false);
        when(bookingRepository.countActiveByDateAndTimeSlotExcludingId(futureDate, "10:00 AM", 50L)).thenReturn(2L);
        when(bookingRepository.existsActiveByDateAndTimeSlotAndTechnicianIdExcludingId(futureDate, "10:00 AM", 42L, 50L))
                .thenReturn(false);
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        Booking updated = bookingService.updateBooking(50L, dto, "jwt");
        assertEquals("Brake Service", updated.getServiceType());
        verify(bookingRepository).countActiveByDateAndTimeSlotExcludingId(futureDate, "10:00 AM", 50L);
    }

    @Test
    void testDeleteBooking_FreesBayInAvailability() {
        Booking existing = new Booking();
        existing.setId(77L);
        existing.setDate(futureDate);
        existing.setTimeSlot("08:30 AM");

        List<Booking> activeList = new ArrayList<>();
        activeList.add(existing);

        when(bookingRepository.findById(77L)).thenReturn(Optional.of(existing));
        doAnswer(inv -> {
            activeList.clear();
            return null;
        }).when(bookingRepository).deleteById(77L);
        when(bookingRepository.findActiveByDate(futureDate)).thenAnswer(inv -> List.copyOf(activeList));

        AvailabilityResponseDTO before = bookingService.getAvailability(futureDate);
        SlotAvailabilityDTO slotBefore = before.getSlots().stream()
                .filter(s -> s.getTimeSlot().equals("08:30 AM")).findFirst().orElseThrow();
        assertEquals(1L, slotBefore.getBooked());
        assertEquals(2L, slotBefore.getFreeBays());

        bookingService.deleteBooking(77L);

        AvailabilityResponseDTO after = bookingService.getAvailability(futureDate);
        SlotAvailabilityDTO slotAfter = after.getSlots().stream()
                .filter(s -> s.getTimeSlot().equals("08:30 AM")).findFirst().orElseThrow();
        assertEquals(0L, slotAfter.getBooked());
        assertEquals(3L, slotAfter.getFreeBays());
        assertTrue(slotAfter.isAvailable());
    }

    @Test
    void testAuthServiceUnavailable_LeavesBookingUnassignedWithoutFailing() {
        BookingRequestDTO dto = baseRequest("KA-01-6666", futureDate, "01:30 PM");

        when(bookingRepository.existsByVehicleNumberAndDate("KA-01-6666", futureDate)).thenReturn(false);
        when(bookingRepository.countActiveByDateAndTimeSlot(futureDate, "01:30 PM")).thenReturn(0L);
        when(authClient.getTechnicians("jwt")).thenReturn(null);
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        Booking created = bookingService.createBooking("cust@example.com", "ROLE_CUSTOMER", dto, "jwt");
        assertNotNull(created);
        assertNull(created.getTechnicianId());
        assertNull(created.getTechnicianName());
    }

    @Test
    void testParallelRequestsAtSlotWithOneFreeBay_ExactlyOneSucceeds() throws Exception {
        ReentrantLock txLock = new ReentrantLock();
        AtomicInteger bookedCount = new AtomicInteger(2); // 2 of 3 bays already booked -> 1 free bay

        doAnswer(inv -> {
            txLock.lock();
            return null;
        }).when(bookingRepository).acquireSlotLock(anyString());

        when(bookingRepository.existsByVehicleNumberAndDate(anyString(), eq(futureDate))).thenReturn(false);
        when(bookingRepository.countActiveByDateAndTimeSlot(futureDate, "03:30 PM"))
                .thenAnswer(inv -> (long) bookedCount.get());
        when(bookingRepository.findActiveByDate(anyString())).thenReturn(Collections.emptyList());
        when(authClient.getTechnicians(anyString()))
                .thenReturn(List.of(new TechnicianInfoDTO(1L, "t1@test.com", "Tech One", "5")));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
            bookedCount.incrementAndGet();
            return inv.getArgument(0);
        });

        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                BookingRequestDTO dto = baseRequest("KA-01-PAR-" + idx, futureDate, "03:30 PM");
                ready.countDown();
                start.await();
                try {
                    bookingService.createBooking("cust" + idx + "@example.com", "ROLE_CUSTOMER", dto, "jwt");
                    return true;
                } catch (ConflictException e) {
                    return false;
                } finally {
                    if (txLock.isHeldByCurrentThread()) {
                        txLock.unlock();
                    }
                }
            }));
        }

        ready.await();
        start.countDown();

        int successes = 0;
        int conflicts = 0;
        for (Future<Boolean> f : futures) {
            if (f.get()) {
                successes++;
            } else {
                conflicts++;
            }
        }
        pool.shutdown();

        assertEquals(1, successes);
        assertEquals(threads - 1, conflicts);
    }
}
