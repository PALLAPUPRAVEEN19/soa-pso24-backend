package soa.service;

import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

import soa.client.BillingClient;
import soa.client.RecordClient;
import soa.dto.BookingRequestDTO;
import soa.entity.Booking;
import soa.exception.BadRequestException;
import soa.repository.BookingRepository;

@ExtendWith(MockitoExtension.class)
public class BookingServiceTest {

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private soa.repository.VehicleRepository vehicleRepository;

    @Mock
    private RecordClient recordClient;

    @Mock
    private BillingClient billingClient;

    @InjectMocks
    private BookingService bookingService;

    private Booking booking;

    @BeforeEach
    void setUp() {
        booking = new Booking();
        booking.setId(1L);
        booking.setUserEmail("user@example.com");
        booking.setVehicleNumber("KA-01-1234");
        booking.setServiceType("General Service");
        booking.setDate(LocalDate.now().toString());
        booking.setStatus("Scheduled");
    }

    @Test
    void testCreateBooking_Success() {
        BookingRequestDTO dto = new BookingRequestDTO();
        dto.setVehicleNumber("KA-01-1234");
        dto.setServiceType("General Service");
        dto.setDate(LocalDate.now().toString());

        when(bookingRepository.existsByVehicleNumberAndDate(anyString(), any())).thenReturn(false);
        when(bookingRepository.save(any(Booking.class))).thenReturn(booking);

        Booking created = bookingService.createBooking("user@example.com", dto);

        assertNotNull(created);
        assertEquals("KA-01-1234", created.getVehicleNumber());
        verify(bookingRepository, times(1)).save(any(Booking.class));
    }

    @Test
    void testCreateBooking_WithVehicleId_Success() {
        BookingRequestDTO dto = new BookingRequestDTO();
        dto.setVehicleId(10L);
        dto.setServiceType("General Service");
        dto.setDate(LocalDate.now().toString());

        soa.entity.Vehicle vehicle = new soa.entity.Vehicle();
        vehicle.setId(10L);
        vehicle.setUserEmail("user@example.com");
        vehicle.setVehicleNumber("KA-01-9999");

        when(vehicleRepository.findById(10L)).thenReturn(Optional.of(vehicle));
        when(bookingRepository.existsByVehicleNumberAndDate("KA-01-9999", dto.getDate())).thenReturn(false);
        when(bookingRepository.save(any(Booking.class))).thenReturn(booking);

        Booking created = bookingService.createBooking("user@example.com", dto);

        assertNotNull(created);
        verify(vehicleRepository, times(1)).findById(10L);
        verify(bookingRepository, times(1)).save(any(Booking.class));
    }

    @Test
    void testCreateBooking_DuplicateSlot_ThrowsBadRequest() {
        BookingRequestDTO dto = new BookingRequestDTO();
        dto.setVehicleNumber("KA-01-1234");
        dto.setDate(LocalDate.now().toString());

        when(bookingRepository.existsByVehicleNumberAndDate(anyString(), any())).thenReturn(true);

        assertThrows(BadRequestException.class, () -> {
            bookingService.createBooking("user@example.com", dto);
        });
    }

    @Test
    void testCreateBooking_VehicleBelongsToOtherUser_ThrowsAccessDenied() {
        BookingRequestDTO dto = new BookingRequestDTO();
        dto.setVehicleId(10L);
        dto.setServiceType("General Service");
        dto.setDate(LocalDate.now().toString());

        soa.entity.Vehicle vehicle = new soa.entity.Vehicle();
        vehicle.setId(10L);
        vehicle.setUserEmail("otheruser@example.com");
        vehicle.setVehicleNumber("KA-01-9999");

        when(vehicleRepository.findById(10L)).thenReturn(Optional.of(vehicle));

        assertThrows(org.springframework.security.access.AccessDeniedException.class, () -> {
            bookingService.createBooking("user@example.com", "ROLE_CUSTOMER", dto);
        });
    }

    @Test
    void testCreateBooking_MissingVehicleIdAndVehicleNumber_ThrowsBadRequest() {
        BookingRequestDTO dto = new BookingRequestDTO();
        dto.setServiceType("General Service");
        dto.setDate(LocalDate.now().toString());

        assertThrows(BadRequestException.class, () -> {
            bookingService.createBooking("user@example.com", "ROLE_CUSTOMER", dto);
        });
    }

    @Test
    void testCompleteBooking_Success() {
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(booking);
        when(recordClient.createRecord(anyMap(), eq("mock-token"))).thenReturn(Map.of("recordId", 100L));

        Booking completed = bookingService.completeBooking(1L, "mock-token");

        assertNotNull(completed);
        assertTrue("Completed".equalsIgnoreCase(completed.getStatus()));
        verify(recordClient, times(1)).createRecord(anyMap(), eq("mock-token"));
    }

    @Test
    void testCompleteBooking_AlreadyCompleted_ThrowsBadRequest() {
        booking.setStatus("Completed");
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));

        assertThrows(BadRequestException.class, () -> {
            bookingService.completeBooking(1L, "mock-token");
        });
    }

    @Test
    void testCompleteBooking_DownstreamFailure_ThrowsServiceUnavailable() {
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(booking);
        doThrow(new soa.exception.ServiceUnavailableException("Record service unavailable"))
                .when(recordClient).createRecord(anyMap(), eq("mock-token"));

        assertThrows(soa.exception.ServiceUnavailableException.class, () -> {
            bookingService.completeBooking(1L, "mock-token");
        });
    }

    @Test
    void testDeleteBooking_Success() {
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));

        bookingService.deleteBooking(1L);

        verify(bookingRepository, times(1)).deleteById(1L);
    }

    @Test
    void testDeleteBooking_NotFound_ThrowsResourceNotFoundException() {
        when(bookingRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(soa.exception.ResourceNotFoundException.class, () -> {
            bookingService.deleteBooking(99L);
        });
    }

    @Test
    void testUpdateBooking_NotFound_ThrowsResourceNotFoundException() {
        when(bookingRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(soa.exception.ResourceNotFoundException.class, () -> {
            bookingService.updateBooking(99L, new BookingRequestDTO());
        });
    }

    @Test
    void testCreateBooking_VehicleNotFound_ThrowsResourceNotFoundException() {
        BookingRequestDTO dto = new BookingRequestDTO();
        dto.setVehicleId(999L);
        dto.setDate(LocalDate.now().toString());

        when(vehicleRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(soa.exception.ResourceNotFoundException.class, () -> {
            bookingService.createBooking("user@example.com", dto);
        });
    }

    @Test
    void testCreateBooking_BlankVehicle_ThrowsBadRequest() {
        BookingRequestDTO dto = new BookingRequestDTO();
        dto.setVehicleNumber("  ");
        dto.setDate(LocalDate.now().toString());

        assertThrows(BadRequestException.class, () -> {
            bookingService.createBooking("user@example.com", dto);
        });
    }

    @Test
    void testGetAllBookings_AdminRole_ReturnsAll() {
        when(bookingRepository.findAll()).thenReturn(java.util.List.of(booking));
        var result = bookingService.getAllBookings("user@example.com", "ADMIN");
        assertEquals(1, result.size());
        verify(bookingRepository, times(1)).findAll();
    }

    @Test
    void testGetAllBookings_CustomerRole_ReturnsUserBookings() {
        when(bookingRepository.findByUserEmailIgnoreCase("user@example.com")).thenReturn(java.util.List.of(booking));
        var result = bookingService.getAllBookings("user@example.com", "CUSTOMER");
        assertEquals(1, result.size());
        verify(bookingRepository, times(1)).findByUserEmailIgnoreCase("user@example.com");
    }

    @Test
    void testGetAllBookings_TechnicianRole_ReturnsAssignedBookings() {
        when(bookingRepository.findByTechnicianName("tech@example.com")).thenReturn(java.util.List.of(booking));
        var result = bookingService.getAllBookings("tech@example.com", "TECHNICIAN");
        assertEquals(1, result.size());
        verify(bookingRepository, times(1)).findByTechnicianName("tech@example.com");
    }
}