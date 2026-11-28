package soa.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import soa.client.BookingClient;
import soa.client.RecordClient;
import soa.entity.Invoice;
import soa.exception.ResourceNotFoundException;
import soa.repository.InvoiceRepository;

@Service
public class InvoiceService {

    private static final Logger logger = LoggerFactory.getLogger(InvoiceService.class);

    private final InvoiceRepository repository;
    private final RecordClient recordClient;
    private final BookingClient bookingClient;

    public InvoiceService(InvoiceRepository repository, RecordClient recordClient, BookingClient bookingClient) {
        this.repository = repository;
        this.recordClient = recordClient;
        this.bookingClient = bookingClient;
    }

    @SuppressWarnings("unchecked")
    public Invoice generateInvoice(Long serviceRecordId, String jwtToken) {
        logger.info("[InvoiceService] Generating invoice for serviceRecordId: {}", serviceRecordId);

        Map<String, Object> recordResponse = recordClient.getServiceRecordById(serviceRecordId, jwtToken);
        Map<String, Object> recordData = recordResponse;

        if (recordResponse != null && recordResponse.containsKey("data") && recordResponse.get("data") instanceof Map) {
            recordData = (Map<String, Object>) recordResponse.get("data");
        }

        if (recordData == null) {
            throw new ResourceNotFoundException("Service record not found with id: " + serviceRecordId);
        }

        Long vehicleId = recordData.get("vehicleId") != null ? Long.valueOf(recordData.get("vehicleId").toString()) : null;
        Long bookingId = recordData.get("bookingId") != null ? Long.valueOf(recordData.get("bookingId").toString()) : null;
        String workPerformed = recordData.get("workPerformed") != null ? recordData.get("workPerformed").toString() : "General Maintenance";
        String partsUsed = recordData.get("partsUsed") != null ? recordData.get("partsUsed").toString() : "Standard Replacement Parts";
        String serviceDetails = recordData.get("serviceDetails") != null ? recordData.get("serviceDetails").toString() : "";

        String customerName = null;
        String vehicleNumber = null;

        if (bookingId != null) {
            try {
                Map<String, Object> bookingResponse = bookingClient.getBookingById(bookingId, jwtToken);
                Map<String, Object> bookingData = bookingResponse;
                if (bookingResponse != null && bookingResponse.containsKey("data") && bookingResponse.get("data") instanceof Map) {
                    bookingData = (Map<String, Object>) bookingResponse.get("data");
                }
                if (bookingData != null) {
                    customerName = bookingData.get("customerName") != null ? bookingData.get("customerName").toString() : bookingData.get("userEmail") != null ? bookingData.get("userEmail").toString() : null;
                    vehicleNumber = bookingData.get("vehicleNumber") != null ? bookingData.get("vehicleNumber").toString() : null;
                }
            } catch (Exception e) {
                logger.warn("[InvoiceService] Inter-service lookup to bookingservice for bookingId {} failed: {}", bookingId, e.getMessage());
            }
        }

        String lineItems = "Labor: " + workPerformed + " | Parts: " + partsUsed;
        if (!serviceDetails.isBlank()) {
            lineItems += " | Details: " + serviceDetails;
        }

        Invoice invoice = new Invoice();
        invoice.setServiceRecordId(serviceRecordId);
        invoice.setBookingId(bookingId);
        invoice.setVehicleId(vehicleId);
        invoice.setCustomerName(customerName);
        invoice.setVehicleNumber(vehicleNumber);
        invoice.setLineItems(lineItems);
        invoice.setTotalAmount(new BigDecimal("150.00"));
        invoice.setStatus("GENERATED");
        invoice.setGeneratedAt(LocalDateTime.now());

        Invoice saved = repository.save(invoice);
        logger.info("[InvoiceService] Invoice generated with ID: {} for vehicle ID: {}", saved.getInvoiceId(), vehicleId);
        return saved;
    }

    public Invoice getInvoiceById(Long id) {
        logger.info("[InvoiceService] Fetching invoice ID: {}", id);
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found with id: " + id));
    }

    public List<Invoice> getInvoicesByVehicleId(Long vehicleId) {
        logger.info("[InvoiceService] Fetching invoices for vehicle ID: {}", vehicleId);
        return repository.findByVehicleId(vehicleId);
    }

    public List<Invoice> getAllInvoices() {
        logger.info("[InvoiceService] Fetching all invoices");
        return repository.findAll();
    }
}