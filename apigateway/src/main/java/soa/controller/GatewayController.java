package soa.controller;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;

import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import soa.service.GatewayService;

/*
 * =========================================================================================
 * 🧪 HOW TO TEST CLIENT-SIDE ROUND-ROBIN LOAD BALANCING WITH MULTIPLE SERVICE INSTANCES:
 * =========================================================================================
 * 1. Start Eureka Server (eurekaserver) on port 8761.
 * 2. Start the first instance of billingservice on port 8085:
 *    mvn spring-boot:run -Dspring-boot.run.arguments="--server.port=8085"
 * 3. Start a second instance of billingservice on a different port (e.g. 8086):
 *    mvn spring-boot:run -Dspring-boot.run.arguments="--server.port=8086"
 * 4. Start apigateway (port 8080).
 * 5. Verify Eureka dashboard at http://localhost:8761 that 'BILLINGSERVICE' shows 2 registered instances.
 * 6. Send consecutive requests through the gateway:
 *    GET http://localhost:8080/gateway/billingservice/api/bills (with Bearer JWT token in Authorization header).
 * 7. Observe the apigateway logs:
 *    "Gateway forwarding GET request to target instance [billingservice:8085]: http://localhost:8085/api/bills"
 *    "Gateway forwarding GET request to target instance [billingservice:8086]: http://localhost:8086/api/bills"
 *    The LoadBalancerClient resolves target instances via Eureka and distributes requests round-robin between ports 8085 and 8086.
 * =========================================================================================
 */

@RestController
@RequestMapping("/gateway")
public class GatewayController {

    private final GatewayService gatewayService;

    public GatewayController(GatewayService gatewayService) {
        this.gatewayService = gatewayService;
    }

    // ✅ Route for bookingservice (dynamic resolution via Eureka spring.application.name = bookingservice)
    @RequestMapping(value = "/bookingservice/**", method = {RequestMethod.GET, RequestMethod.POST, RequestMethod.PUT, RequestMethod.DELETE, RequestMethod.PATCH})
    public ResponseEntity<String> forwardBookingRequest(
            @RequestBody(required = false) Map<String, Object> data,
            @RequestHeader(value = "Authorization", required = false) String token,
            HttpServletRequest request,
            HttpMethod method
    ) {
        String endpoint = extractEndpoint(request, "bookingservice");
        return gatewayService.invokeService(method, "bookingservice", endpoint, data, token);
    }

    // ✅ Route for servicerecordservice (dynamic resolution via Eureka spring.application.name = servicerecordservice)
    @RequestMapping(value = "/servicerecordservice/**", method = {RequestMethod.GET, RequestMethod.POST, RequestMethod.PUT, RequestMethod.DELETE, RequestMethod.PATCH})
    public ResponseEntity<String> forwardServiceRecordRequest(
            @RequestBody(required = false) Map<String, Object> data,
            @RequestHeader(value = "Authorization", required = false) String token,
            HttpServletRequest request,
            HttpMethod method
    ) {
        String endpoint = extractEndpoint(request, "servicerecordservice");
        return gatewayService.invokeService(method, "servicerecordservice", endpoint, data, token);
    }

    // ✅ Route for billingservice (dynamic resolution via Eureka spring.application.name = billingservice)
    @RequestMapping(value = "/billingservice/**", method = {RequestMethod.GET, RequestMethod.POST, RequestMethod.PUT, RequestMethod.DELETE, RequestMethod.PATCH})
    public ResponseEntity<String> forwardBillingRequest(
            @RequestBody(required = false) Map<String, Object> data,
            @RequestHeader(value = "Authorization", required = false) String token,
            HttpServletRequest request,
            HttpMethod method
    ) {
        String endpoint = extractEndpoint(request, "billingservice");
        return gatewayService.invokeService(method, "billingservice", endpoint, data, token);
    }

    // ✅ Generic route for any other Eureka registered service
    @RequestMapping(value = "/{service}/**", method = {RequestMethod.GET, RequestMethod.POST, RequestMethod.PUT, RequestMethod.DELETE, RequestMethod.PATCH})
    public ResponseEntity<String> forwardGenericRequest(
            @PathVariable String service,
            @RequestBody(required = false) Map<String, Object> data,
            @RequestHeader(value = "Authorization", required = false) String token,
            HttpServletRequest request,
            HttpMethod method
    ) {
        String endpoint = extractEndpoint(request, service);
        return gatewayService.invokeService(method, service, endpoint, data, token);
    }

    private String extractEndpoint(HttpServletRequest request, String service) {
        String path = request.getRequestURI();
        String query = request.getQueryString();
        int serviceIndex = path.indexOf("/" + service);
        String endpoint = path;
        if (serviceIndex != -1) {
            String subPath = path.substring(serviceIndex + service.length() + 1);
            if (subPath.startsWith("/")) {
                subPath = subPath.substring(1);
            }
            endpoint = subPath;
        }
        return (query != null && !query.isBlank()) ? endpoint + "?" + query : endpoint;
    }
}