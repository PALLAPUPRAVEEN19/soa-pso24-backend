package soa.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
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
import soa.client.RecordClient;
import soa.entity.Invoice;
import soa.exception.ResourceNotFoundException;
import soa.exception.ServiceUnavailableException;
import soa.repository.InvoiceRepository;

@ExtendWith(MockitoExtension.class)
public class InvoiceServiceTest {

    @Mock
    private InvoiceRepository repository;

    @Mock
    private RecordClient recordClient;

    @Mock
    private BookingClient bookingClient;

    @InjectMocks
    private InvoiceService invoiceService;

    private Invoice invoice;

    @BeforeEach
    void setUp() {
        invoice = new Invoice();
        invoice.setInvoiceId(50L);
        invoice.setServiceRecordId(10L);
        invoice.setBookingId(1L);
        invoice.setVehicleId(101L);
        invoice.setLineItems("Labor: Oil Change | Parts: Filter & Oil");
        invoice.setTotalAmount(new BigDecimal("150.00"));
        invoice.setStatus("GENERATED");
        invoice.setGeneratedAt(LocalDateTime.now());
    }

    @Test
    void testGenerateInvoice_Success() {
        Map<String, Object> serviceRecordData = Map.of(
                "recordId", 10L,
                "bookingId", 1L,
                "vehicleId", 101L,
                "workPerformed", "Oil Change",
                "partsUsed", "Filter & Oil"
        );

        when(recordClient.getServiceRecordById(eq(10L), eq("jwt-token"))).thenReturn(serviceRecordData);
        when(repository.save(any(Invoice.class))).thenReturn(invoice);

        Invoice generated = invoiceService.generateInvoice(10L, "jwt-token");

        assertNotNull(generated);
        assertEquals(50L, generated.getInvoiceId());
        assertEquals("GENERATED", generated.getStatus());
        verify(recordClient, times(1)).getServiceRecordById(eq(10L), eq("jwt-token"));
    }

    @Test
    void testGenerateInvoice_RecordNotFound_ThrowsException() {
        when(recordClient.getServiceRecordById(eq(99L), eq("jwt-token"))).thenReturn(null);

        assertThrows(ResourceNotFoundException.class, () -> {
            invoiceService.generateInvoice(99L, "jwt-token");
        });
    }

    @Test
    void testGenerateInvoice_DownstreamRecordFailure_ThrowsServiceUnavailable() {
        doThrow(new ServiceUnavailableException("Record service down"))
                .when(recordClient).getServiceRecordById(eq(10L), eq("jwt-token"));

        assertThrows(ServiceUnavailableException.class, () -> {
            invoiceService.generateInvoice(10L, "jwt-token");
        });
    }

    @Test
    void testGetInvoiceById_Success() {
        when(repository.findById(50L)).thenReturn(Optional.of(invoice));

        Invoice found = invoiceService.getInvoiceById(50L);

        assertNotNull(found);
        assertEquals(101L, found.getVehicleId());
    }

    @Test
    void testGetInvoiceById_NotFound_ThrowsException() {
        when(repository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> {
            invoiceService.getInvoiceById(999L);
        });
    }

    @Test
    void testGetInvoicesByVehicleId() {
        when(repository.findByVehicleId(101L)).thenReturn(List.of(invoice));

        List<Invoice> invoices = invoiceService.getInvoicesByVehicleId(101L);

        assertEquals(1, invoices.size());
    }
}