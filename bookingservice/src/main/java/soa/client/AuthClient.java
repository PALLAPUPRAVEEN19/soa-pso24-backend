package soa.client;

import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import soa.dto.ApiResponse;
import soa.dto.TechnicianInfoDTO;

@Component
public class AuthClient {

    private static final Logger logger = LoggerFactory.getLogger(AuthClient.class);
    private static final String SERVICE_URL = "http://authservice";
    private static final Duration TIMEOUT = Duration.ofSeconds(4);

    private final WebClient webClient;

    public AuthClient(WebClient.Builder webClientBuilder) {
        this.webClient = webClientBuilder.baseUrl(SERVICE_URL).build();
    }

    public List<TechnicianInfoDTO> getTechnicians(String jwtToken) {
        try {
            WebClient.RequestHeadersSpec<?> spec = webClient.get()
                    .uri("/api/auth/technicians");

            if (jwtToken != null && !jwtToken.isBlank()) {
                String bearer = jwtToken.startsWith("Bearer ") ? jwtToken : "Bearer " + jwtToken;
                spec = spec.header("Authorization", bearer);
            }

            ApiResponse<List<TechnicianInfoDTO>> response = spec.retrieve()
                    .bodyToMono(new ParameterizedTypeReference<ApiResponse<List<TechnicianInfoDTO>>>() {})
                    .timeout(TIMEOUT)
                    .block();

            return response != null ? response.getData() : null;
        } catch (Exception e) {
            logger.warn("[AuthClient] Could not fetch technicians from authservice: {}", e.getMessage());
            return null;
        }
    }
}
