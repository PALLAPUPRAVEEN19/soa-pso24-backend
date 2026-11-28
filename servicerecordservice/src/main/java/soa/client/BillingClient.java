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
public class BillingClient {

    private static final Logger logger = LoggerFactory.getLogger(BillingClient.class);
    private static final String SERVICE_URL = "http://billingservice";
    private static final Duration TIMEOUT = Duration.ofSeconds(4);

    private final WebClient webClient;

    public BillingClient(WebClient.Builder webClientBuilder) {
        this.webClient = webClientBuilder.baseUrl(SERVICE_URL).build();
    }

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
            logger.error("❌ [BillingClient] Billing service endpoint not found: {}", e.getMessage());
            throw new ResourceNotFoundException("Billing service endpoint /api/invoices/generate/" + serviceRecordId + " not found");
        } catch (WebClientResponseException.BadRequest e) {
            logger.error("❌ [BillingClient] Error from billingservice: {} - {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new BadRequestException("Error generating invoice from billing service: " + e.getResponseBodyAsString());
        } catch (Exception e) {
            logger.error("❌ [BillingClient] Downstream call to billingservice failed: {}", e.getMessage());
            throw new ServiceUnavailableException("Downstream call to billingservice failed: " + e.getMessage());
        }
    }
}
