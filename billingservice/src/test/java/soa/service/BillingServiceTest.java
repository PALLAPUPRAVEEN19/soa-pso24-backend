package soa.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

import soa.client.BookingClient;
import soa.dto.BillDTO;
import soa.entity.Bill;
import soa.exception.BadRequestException;
import soa.exception.ResourceNotFoundException;
import soa.repository.BillRepository;

@ExtendWith(MockitoExtension.class)
public class BillingServiceTest {

    @Mock
    private BillRepository repository;

    @Mock
    private BookingClient bookingClient;

    @InjectMocks
    private BillingService billingService;

    private Bill bill;

    @BeforeEach
    void setUp() {
        bill = new Bill();
        bill.setBillId(1L);
        bill.setBookingId(10L);
        bill.setRecordId(20L);
        bill.setCustomerName("John Doe");
        bill.setVehicleNumber("KA-01-1234");
        bill.setAmount(new BigDecimal("250.00"));
        bill.setStatus("PENDING");
        bill.setGeneratedDate(LocalDate.now());
    }

    @Test
    void testCreateBill_Success() {
        BillDTO dto = new BillDTO();
        dto.setBookingId(10L);
        dto.setRecordId(20L);
        dto.setCustomerName("John Doe");
        dto.setVehicleNumber("KA-01-1234");
        dto.setAmount(new BigDecimal("250.00"));

        when(repository.save(any(Bill.class))).thenReturn(bill);

        Bill created = billingService.createBill(dto);

        assertNotNull(created);
        assertEquals(1L, created.getBillId());
        assertEquals(new BigDecimal("250.00"), created.getAmount());
        verify(repository).save(any(Bill.class));
    }

    @Test
    void testGetBillById_Success() {
        when(repository.findById(1L)).thenReturn(Optional.of(bill));

        Bill found = billingService.getBillById(1L);

        assertNotNull(found);
        assertEquals("KA-01-1234", found.getVehicleNumber());
    }

    @Test
    void testGetBillById_NotFound_ThrowsException() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> {
            billingService.getBillById(99L);
        });
    }

    @Test
    void testGetBillsByBookingId() {
        when(repository.findByBookingId(10L)).thenReturn(List.of(bill));

        List<Bill> list = billingService.getBillsByBookingId(10L);

        assertEquals(1, list.size());
    }

    @Test
    void testUpdateBillStatus_Success() {
        when(repository.findById(1L)).thenReturn(Optional.of(bill));
        when(repository.save(any(Bill.class))).thenReturn(bill);

        Bill updated = billingService.updateBillStatus(1L, "CANCELLED");

        assertNotNull(updated);
        assertEquals("CANCELLED", updated.getStatus());
        verify(repository).save(bill);
    }

    @Test
    void testUpdateBillStatus_NotFound_ThrowsException() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> {
            billingService.updateBillStatus(99L, "CANCELLED");
        });
    }

    @Test
    void testProcessPayment_Success() {
        when(repository.findById(1L)).thenReturn(Optional.of(bill));
        when(repository.save(any(Bill.class))).thenReturn(bill);

        Bill paid = billingService.processPayment(1L);

        assertNotNull(paid);
        assertEquals("PAID", paid.getStatus());
    }

    @Test
    void testProcessPayment_NotFound_ThrowsException() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> {
            billingService.processPayment(99L);
        });
    }

    @Test
    void testProcessPayment_AlreadyPaid_ThrowsBadRequest() {
        bill.setStatus("PAID");
        when(repository.findById(1L)).thenReturn(Optional.of(bill));

        assertThrows(BadRequestException.class, () -> {
            billingService.processPayment(1L);
        });
    }

    @Test
    void testGetAllBills_AdminRole_ReturnsAll() {
        when(repository.findAll()).thenReturn(List.of(bill));

        List<Bill> list = billingService.getAllBills("admin@precision.com", "ADMIN", "jwt-token");

        assertEquals(1, list.size());
        verify(repository).findAll();
    }

    @Test
    void testGetAllBills_CustomerRole_ReturnsCustomerBills() {
        when(bookingClient.getUserBookings("cust-token")).thenReturn(List.of(Map.of("id", 10L)));
        when(repository.findByBookingIdIn(List.of(10L))).thenReturn(List.of(bill));

        List<Bill> list = billingService.getAllBills("user@precision.com", "CUSTOMER", "cust-token");

        assertEquals(1, list.size());
        verify(repository).findByBookingIdIn(List.of(10L));
    }
}
