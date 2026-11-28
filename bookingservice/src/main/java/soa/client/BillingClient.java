package soa.client;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import soa.exception.BadRequestException;
import soa.exception.ResourceNotFoundException;
import soa.exception.ServiceUnavailableException;

@Component
public class BillingClient {

    private static final Logger logger = LoggerFactory.getLogger(BillingClient.class);
    private static final String SERVICE_URL = "http://billingservice";
    private static final Duration TIMEOUT = Duration.ofSeconds(4);

    private final WebClient webClient;

    public BillingClient(WebClient.Builder webClientBuilder) {
        this.webClient = webClientBuilder.baseUrl(SERVICE_URL).build();
    }

    // ✅ Create bill
    public Map<String, Object> createBill(Map<String, Object> billPayload, String jwtToken) {
        logger.info("📡 [BillingClient] Calling POST /api/bills on billingservice");
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> response = webClient.post()
                    .uri("/api/bills")
                    .header("Authorization", "Bearer " + jwtToken)
                    .bodyValue(billPayload)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .timeout(TIMEOUT)
                    .block();
            logger.info("✅ [BillingClient] Bill created successfully");
            return response;
        } catch (WebClientResponseException.NotFound e) {
            throw new ResourceNotFoundException("Billing service returned 404");
        } catch (WebClientResponseException.BadRequest e) {
            logger.error("❌ [BillingClient] Error calling billingservice: {} - {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new BadRequestException("Error from billing service: " + e.getMessage());
        } catch (Exception e) {
            logger.error("❌ [BillingClient] Downstream call to billingservice failed: {}", e.getMessage());
            throw new ServiceUnavailableException("Billing service unavailable: " + e.getMessage());
        }
    }

    // ✅ Get bills by booking ID
    public List<Map<String, Object>> getBillsByBookingId(Long bookingId, String jwtToken) {
        logger.info("📡 [BillingClient] Calling GET /api/bills/booking/{} on billingservice", bookingId);
        try {
            return webClient.get()
                    .uri("/api/bills/booking/{bookingId}", bookingId)
                    .header("Authorization", "Bearer " + jwtToken)
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<List<Map<String, Object>>>() {})
                    .timeout(TIMEOUT)
                    .block();
        } catch (WebClientResponseException.NotFound e) {
            throw new ResourceNotFoundException("Bills not found for booking: " + bookingId);
        } catch (WebClientResponseException.BadRequest e) {
            logger.error("❌ [BillingClient] Error fetching bills: {}", e.getMessage());
            throw new BadRequestException("Error fetching bills: " + e.getMessage());
        } catch (Exception e) {
            logger.error("❌ [BillingClient] Downstream call to billingservice failed: {}", e.getMessage());
            throw new ServiceUnavailableException("Billing service unavailable: " + e.getMessage());
        }
    }

    // ✅ Update bill status
    public Map<String, Object> updateBillStatus(Long billId, String status, String jwtToken) {
        logger.info("📡 [BillingClient] Calling PUT /api/bills/{}/status on billingservice", billId);
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> response = webClient.put()
                    .uri("/api/bills/{id}/status", billId)
                    .header("Authorization", "Bearer " + jwtToken)
                    .bodyValue(Map.of("status", status))
                    .retrieve()
                    .bodyToMono(Map.class)
                    .timeout(TIMEOUT)
                    .block();
            logger.info("✅ [BillingClient] Bill ID: {} status updated to: {}", billId, status);
            return response;
        } catch (WebClientResponseException.NotFound e) {
            throw new ResourceNotFoundException("Bill not found with id: " + billId);
        } catch (WebClientResponseException.BadRequest e) {
            logger.error("❌ [BillingClient] Error updating bill status: {}", e.getMessage());
            throw new BadRequestException("Error updating bill status: " + e.getMessage());
        } catch (Exception e) {
            logger.error("❌ [BillingClient] Downstream call to billingservice failed: {}", e.getMessage());
            throw new ServiceUnavailableException("Billing service unavailable: " + e.getMessage());
        }
    }

    // ✅ Generate invoice
    public Map<String, Object> generateInvoice(Long serviceRecordId, String jwtToken) {
        logger.info("📡 [BillingClient] Calling POST /api/invoices/generate/{} on billingservice", serviceRecordId);
        try {
            WebClient.RequestBodySpec spec = webClient.post()
                    .uri("/api/invoices/generate/{serviceRecordId}", serviceRecordId);

            if (jwtToken != null && !jwtToken.isBlank()) {
                spec.header("Authorization", jwtToken.startsWith("Bearer ") ? jwtToken : "Bearer " + jwtToken);
            }

            @SuppressWarnings("unchecked")
            Map<String, Object> response = spec.retrieve()
                    .bodyToMono(Map.class)
                    .timeout(TIMEOUT)
                    .block();
            logger.info("✅ [BillingClient] Invoice generated successfully via billingservice");
            return response;
        } catch (WebClientResponseException.NotFound e) {
            throw new ResourceNotFoundException("Billing service endpoint /api/invoices/generate/" + serviceRecordId + " not found");
        } catch (WebClientResponseException.BadRequest e) {
            logger.error("❌ [BillingClient] Error from billingservice: {} - {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new BadRequestException("Error generating invoice from billing service: " + e.getResponseBodyAsString());
        } catch (Exception e) {
            logger.error("❌ [BillingClient] Downstream call to billingservice failed: {}", e.getMessage());
            throw new ServiceUnavailableException("Billing service unavailable: " + e.getMessage());
        }
    }
}
