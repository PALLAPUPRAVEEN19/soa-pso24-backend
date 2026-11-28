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
public class BookingClient {

    private static final Logger logger = LoggerFactory.getLogger(BookingClient.class);
    private static final String SERVICE_URL = "http://bookingservice";
    private static final Duration TIMEOUT = Duration.ofSeconds(4);

    private final WebClient webClient;

    public BookingClient(WebClient.Builder webClientBuilder) {
        this.webClient = webClientBuilder.baseUrl(SERVICE_URL).build();
    }

    public Map<String, Object> getBookingById(Long bookingId, String jwtToken) {
        logger.info("[BookingClient] Calling GET /api/bookings/{} on bookingservice", bookingId);
        try {
            WebClient.RequestHeadersSpec<?> spec = webClient.get()
                    .uri("/api/bookings/{id}", bookingId);

            if (jwtToken != null && !jwtToken.isBlank()) {
                spec = spec.header("Authorization", jwtToken.startsWith("Bearer ") ? jwtToken : "Bearer " + jwtToken);
            }

            @SuppressWarnings("unchecked")
            Map<String, Object> response = spec.retrieve()
                    .bodyToMono(Map.class)
                    .timeout(TIMEOUT)
                    .block();
            logger.info("[BookingClient] Booking fetched successfully");
            return response;
        } catch (WebClientResponseException.NotFound e) {
            throw new ResourceNotFoundException("Booking not found with id: " + bookingId);
        } catch (WebClientResponseException e) {
            logger.error("[BookingClient] Error fetching booking: {}", e.getMessage());
            throw new BadRequestException("Error fetching booking: " + e.getMessage());
        } catch (Exception e) {
            logger.error("[BookingClient] Downstream call to bookingservice failed: {}", e.getMessage());
            throw new ServiceUnavailableException("Booking service unavailable: " + e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    public java.util.List<Map<String, Object>> getUserBookings(String jwtToken) {
        logger.info("📡 [BookingClient] Calling GET /api/bookings on bookingservice");
        try {
            WebClient.RequestHeadersSpec<?> spec = webClient.get().uri("/api/bookings");

            if (jwtToken != null && !jwtToken.isBlank()) {
                spec = spec.header("Authorization", jwtToken.startsWith("Bearer ") ? jwtToken : "Bearer " + jwtToken);
            }

            Map<String, Object> response = spec.retrieve()
                    .bodyToMono(Map.class)
                    .timeout(TIMEOUT)
                    .block();

            if (response != null && response.containsKey("data") && response.get("data") instanceof java.util.List) {
                return (java.util.List<Map<String, Object>>) response.get("data");
            }
            return java.util.Collections.emptyList();
        } catch (WebClientResponseException e) {
            logger.error("❌ [BookingClient] Error fetching user bookings: {}", e.getMessage());
            return java.util.Collections.emptyList();
        } catch (Exception e) {
            logger.error("❌ [BookingClient] Downstream call to bookingservice failed: {}", e.getMessage());
            return java.util.Collections.emptyList();
        }
    }
}