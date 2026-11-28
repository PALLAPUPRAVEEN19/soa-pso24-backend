package soa.service;

import java.time.LocalDateTime;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class GatewayService {

    private static final Logger logger = LoggerFactory.getLogger(GatewayService.class);
    private static final Set<String> KNOWN_SERVICES = Set.of(
            "authservice", "bookingservice", "servicerecordservice", "billingservice"
    );

    private final LoadBalancerClient loadBalancerClient;
    private final DiscoveryClient discoveryClient;

    public GatewayService(LoadBalancerClient loadBalancerClient,
                          @Autowired(required = false) DiscoveryClient discoveryClient) {
        this.loadBalancerClient = loadBalancerClient;
        this.discoveryClient = discoveryClient;
    }

    public ResponseEntity<String> invokeService(HttpMethod method,
                                               String service,
                                               String endpoint,
                                               Object data,
                                               String token) {

        String lowerService = service != null ? service.toLowerCase() : "";

        // Check if service is known either statically or registered in DiscoveryClient
        boolean isKnown = KNOWN_SERVICES.contains(lowerService);
        if (!isKnown && discoveryClient != null) {
            try {
                isKnown = discoveryClient.getServices().stream().anyMatch(s -> s.equalsIgnoreCase(lowerService));
            } catch (Exception ex) {
                logger.warn("Could not query DiscoveryClient for services: {}", ex.getMessage());
            }
        }

        if (!isKnown) {
            logger.warn("Unknown service requested: {}", service);
            return ResponseEntity.status(404)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(String.format("{\"success\":false,\"message\":\"Service '%s' not found\",\"data\":null,\"timestamp\":\"%s\",\"status\":404}",
                            service, LocalDateTime.now()));
        }

        // Resolve target instance via Eureka-registered LoadBalancerClient for round-robin balancing
        ServiceInstance instance = loadBalancerClient.choose(service);

        if (instance == null) {
            logger.error("No service instances found for registered service {}", service);
            return ResponseEntity.status(503)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(String.format("{\"success\":false,\"message\":\"Service '%s' unavailable\",\"data\":null,\"timestamp\":\"%s\",\"status\":503}",
                            service, LocalDateTime.now()));
        }

        String targetUrl = String.format("%s/%s", instance.getUri(), endpoint);

        logger.info("Gateway forwarding {} request to target instance [{}]: {}", method, instance.getInstanceId(), targetUrl);

        RestClient client = RestClient.create();

        try {
            RestClient.RequestBodySpec requestSpec = client.method(method)
                    .uri(targetUrl)
                    .headers(headers -> {
                        if (token != null && !token.isBlank()) {
                            headers.set(HttpHeaders.AUTHORIZATION, token.startsWith("Bearer ") ? token : "Bearer " + token);
                        }
                    });

            if (data != null && (method == HttpMethod.POST || method == HttpMethod.PUT || method == HttpMethod.PATCH)) {
                requestSpec.contentType(MediaType.APPLICATION_JSON).body(data);
            }

            return requestSpec.retrieve()
                    .toEntity(String.class);

        } catch (org.springframework.web.client.HttpClientErrorException | org.springframework.web.client.HttpServerErrorException ex) {
            logger.error("Error from downstream service {}: {} - {}", service, ex.getStatusCode(), ex.getResponseBodyAsString());
            return ResponseEntity.status(ex.getStatusCode())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(ex.getResponseBodyAsString());
        } catch (Exception ex) {
            logger.error("Gateway error invoking service {}: {}", service, ex.getMessage(), ex);
            return ResponseEntity.status(503)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(String.format("{\"success\":false,\"message\":\"Downstream service unavailable: %s\",\"data\":null,\"timestamp\":\"%s\",\"status\":503}",
                            ex.getMessage(), LocalDateTime.now()));
        }
    }
}