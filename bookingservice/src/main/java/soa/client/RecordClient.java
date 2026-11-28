package soa.client;

import java.time.Duration;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import soa.exception.BadRequestException;
import soa.exception.ResourceNotFoundException;
import soa.exception.ServiceUnavailableException;

@Component
public class RecordClient {

    private static final Logger logger = LoggerFactory.getLogger(RecordClient.class);
    private static final String SERVICE_URL = "http://servicerecordservice";
    private static final Duration TIMEOUT = Duration.ofSeconds(4);

    private final WebClient webClient;

    public RecordClient(WebClient.Builder webClientBuilder) {
        this.webClient = webClientBuilder.baseUrl(SERVICE_URL).build();
    }

    // ✅ Create service record
    public Map<String, Object> createRecord(Map<String, Object> recordPayload, String jwtToken) {
        logger.info("📡 [RecordClient] Calling POST /api/records on servicerecordservice");
        try {
            WebClient.RequestBodySpec spec = webClient.post().uri("/api/records");

            if (jwtToken != null && !jwtToken.isBlank()) {
                spec.header("Authorization", jwtToken.startsWith("Bearer ") ? jwtToken : "Bearer " + jwtToken);
            }

            @SuppressWarnings("unchecked")
            Map<String, Object> response = spec.bodyValue(recordPayload)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .timeout(TIMEOUT)
                    .block();
            logger.info("✅ [RecordClient] Service record created successfully");
            return response;
        } catch (WebClientResponseException.NotFound e) {
            logger.error("❌ [RecordClient] servicerecordservice returned 404: {}", e.getMessage());
            throw new ResourceNotFoundException("Service record service returned 404");
        } catch (WebClientResponseException.BadRequest e) {
            logger.error("❌ [RecordClient] Error calling servicerecordservice: {} - {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new BadRequestException("Error from service record service: " + e.getResponseBodyAsString());
        } catch (Exception e) {
            logger.error("❌ [RecordClient] Downstream call to servicerecordservice failed: {}", e.getMessage());
            throw new ServiceUnavailableException("Downstream call to servicerecordservice failed: " + e.getMessage());
        }
    }

    // ✅ Get records by booking ID
    public Object getRecordsByBookingId(Long bookingId, String jwtToken) {
        logger.info("📡 [RecordClient] Calling GET /api/records/vehicle/{} on servicerecordservice", bookingId);
        try {
            WebClient.RequestHeadersSpec<?> spec = webClient.get().uri("/api/records");

            if (jwtToken != null && !jwtToken.isBlank()) {
                spec.header("Authorization", jwtToken.startsWith("Bearer ") ? jwtToken : "Bearer " + jwtToken);
            }

            return spec.retrieve()
                    .bodyToMono(Object.class)
                    .timeout(TIMEOUT)
                    .block();
        } catch (WebClientResponseException.NotFound e) {
            throw new ResourceNotFoundException("Records not found for booking: " + bookingId);
        } catch (WebClientResponseException.BadRequest e) {
            logger.error("❌ [RecordClient] Bad request fetching records: {}", e.getMessage());
            throw new BadRequestException("Error fetching records: " + e.getMessage());
        } catch (Exception e) {
            logger.error("❌ [RecordClient] Downstream call to servicerecordservice failed: {}", e.getMessage());
            throw new ServiceUnavailableException("Service record service unavailable: " + e.getMessage());
        }
    }

    // ✅ Update record status
    public Map<String, Object> updateRecord(Long recordId, Map<String, Object> payload, String jwtToken) {
        logger.info("📡 [RecordClient] Calling PUT /api/records/{} on servicerecordservice", recordId);
        try {
            WebClient.RequestBodySpec spec = webClient.put().uri("/api/records/{id}", recordId);

            if (jwtToken != null && !jwtToken.isBlank()) {
                spec.header("Authorization", jwtToken.startsWith("Bearer ") ? jwtToken : "Bearer " + jwtToken);
            }

            @SuppressWarnings("unchecked")
            Map<String, Object> response = spec.bodyValue(payload)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .timeout(TIMEOUT)
                    .block();
            logger.info("✅ [RecordClient] Record ID: {} updated successfully", recordId);
            return response;
        } catch (WebClientResponseException.NotFound e) {
            throw new ResourceNotFoundException("Service record not found with id: " + recordId);
        } catch (WebClientResponseException.BadRequest e) {
            logger.error("❌ [RecordClient] Error updating record: {}", e.getMessage());
            throw new BadRequestException("Error updating record: " + e.getMessage());
        } catch (Exception e) {
            logger.error("❌ [RecordClient] Downstream call to servicerecordservice failed: {}", e.getMessage());
            throw new ServiceUnavailableException("Service record service unavailable: " + e.getMessage());
        }
    }
}
