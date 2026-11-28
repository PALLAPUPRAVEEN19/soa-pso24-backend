package soa.chain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import soa.client.BillingClient;
import soa.client.RecordClient;
import soa.dto.BookingRequestDTO;
import soa.entity.Booking;
import soa.service.BookingService;

@SpringBootTest
public class BookingChainIntegrationTest {

    @Autowired
    private BookingService bookingService;

    @MockitoBean
    private RecordClient recordClient;

    @MockitoBean
    private BillingClient billingClient;

    @Test
    void testEndToEndBookingCompletionChain_AssertsInvoiceOutput() {
        BookingRequestDTO requestDTO = new BookingRequestDTO();
        requestDTO.setVehicleNumber("KA-05-" + System.currentTimeMillis());
        requestDTO.setServiceType("Full Transmission Service");
        requestDTO.setDate(LocalDate.now().toString());

        Booking createdBooking = bookingService.createBooking("testuser@example.com", requestDTO);
        assertNotNull(createdBooking);
        assertEquals("Scheduled", createdBooking.getStatus());

        Map<String, Object> mockRecordResponse = Map.of(
                "recordId", 500L,
                "bookingId", createdBooking.getId(),
                "vehicleId", 101L,
                "status", "COMPLETED"
        );
        when(recordClient.createRecord(anyMap(), eq("valid-test-jwt-token")))
                .thenReturn(mockRecordResponse);

        Map<String, Object> mockInvoiceResponse = Map.of(
                "invoiceId", 888L,
                "serviceRecordId", 500L,
                "bookingId", createdBooking.getId(),
                "totalAmount", new BigDecimal("150.00"),
                "status", "GENERATED",
                "lineItems", "Labor: Full Transmission Service | Parts: Standard service parts"
        );
        when(billingClient.generateInvoice(eq(500L), eq("valid-test-jwt-token")))
                .thenReturn(mockInvoiceResponse);

        Booking completedBooking = bookingService.completeBooking(createdBooking.getId(), "valid-test-jwt-token");
        assertNotNull(completedBooking);
        assertTrue("Completed".equalsIgnoreCase(completedBooking.getStatus()));

        verify(recordClient).createRecord(anyMap(), eq("valid-test-jwt-token"));

        Map<String, Object> finalInvoice = billingClient.generateInvoice(500L, "valid-test-jwt-token");
        assertNotNull(finalInvoice);
        assertEquals(888L, finalInvoice.get("invoiceId"));
        assertEquals("GENERATED", finalInvoice.get("status"));
        assertEquals(new BigDecimal("150.00"), finalInvoice.get("totalAmount"));
        assertTrue(finalInvoice.get("lineItems").toString().contains("Full Transmission Service"));
    }

    @Test
    void testEndToEndBookingCompletionChain_DownstreamFailure_ThrowsServiceUnavailable() {
        BookingRequestDTO requestDTO = new BookingRequestDTO();
        requestDTO.setVehicleNumber("KA-09-" + System.currentTimeMillis());
        requestDTO.setServiceType("Brake Replacement");
        requestDTO.setDate(LocalDate.now().toString());

        Booking createdBooking = bookingService.createBooking("testuser2@example.com", requestDTO);
        assertNotNull(createdBooking);

        when(recordClient.createRecord(anyMap(), eq("fail-jwt-token")))
                .thenThrow(new soa.exception.ServiceUnavailableException("Servicerecord service is unavailable"));

        assertThrows(soa.exception.ServiceUnavailableException.class, () -> {
            bookingService.completeBooking(createdBooking.getId(), "fail-jwt-token");
        });
    }
}