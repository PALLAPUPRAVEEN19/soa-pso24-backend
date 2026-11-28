package soa.client;

import java.util.List;
import java.util.Map;
import java.util.Collections;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import soa.exception.BadRequestException;

@Component
public class BookingClient {

    private static final Logger logger = LoggerFactory.getLogger(BookingClient.class);
    private static final String SERVICE_URL = "http://bookingservice";

    private final WebClient webClient;

    public BookingClient(WebClient.Builder webClientBuilder) {
        this.webClient = webClientBuilder.baseUrl(SERVICE_URL).build();
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> getUserBookings(String jwtToken) {
        logger.info("📡 [BookingClient] Calling GET /api/bookings on bookingservice");
        try {
            WebClient.RequestHeadersSpec<?> spec = webClient.get().uri("/api/bookings");

            if (jwtToken != null && !jwtToken.isBlank()) {
                spec = spec.header("Authorization", jwtToken.startsWith("Bearer ") ? jwtToken : "Bearer " + jwtToken);
            }

            Map<String, Object> response = spec.retrieve()
                    .bodyToMono(Map.class)
                    .timeout(java.time.Duration.ofSeconds(4))
                    .block();

            if (response != null && response.containsKey("data") && response.get("data") instanceof List) {
                return (List<Map<String, Object>>) response.get("data");
            }
            return Collections.emptyList();
        } catch (WebClientResponseException e) {
            logger.error("❌ [BookingClient] Error fetching user bookings: {}", e.getMessage());
            return Collections.emptyList();
        } catch (Exception e) {
            logger.error("❌ [BookingClient] Downstream call to bookingservice failed: {}", e.getMessage());
            return Collections.emptyList();
        }
    }
}
