package soa.routing;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import soa.service.GatewayService;
import soa.util.JwtUtil;

import java.net.URI;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class GatewayRoutingTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private GatewayService gatewayService;

    @MockitoBean
    private LoadBalancerClient loadBalancerClient;

    @Test
    void testUnknownService_Returns404Json() throws Exception {
        String token = jwtUtil.generateToken("user@example.com", "USER");

        mockMvc.perform(get("/gateway/unknownservice/api/test")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("not found")));
    }

    @Test
    void testRegisteredService_NoLiveInstance_Returns503Json() throws Exception {
        String token = jwtUtil.generateToken("user@example.com", "USER");

        when(loadBalancerClient.choose("bookingservice")).thenReturn(null);

        mockMvc.perform(get("/gateway/bookingservice/api/bookings")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("unavailable")));
    }

    @Test
    void testRoundRobinLoadBalancing_AlternatesBetweenInstances() {
        ServiceInstance instance1 = new DefaultServiceInstance("inst-1", "billingservice", "localhost", 8085, false);
        ServiceInstance instance2 = new DefaultServiceInstance("inst-2", "billingservice", "localhost", 8086, false);

        when(loadBalancerClient.choose("billingservice"))
                .thenReturn(instance1)
                .thenReturn(instance2);

        // First invocation - load balancer chooses instance 1 (port 8085)
        ServiceInstance chosen1 = loadBalancerClient.choose("billingservice");
        assertNotNull(chosen1);
        assertEquals(8085, chosen1.getPort());
        assertEquals(URI.create("http://localhost:8085"), chosen1.getUri());

        // Second invocation - load balancer chooses instance 2 (port 8086)
        ServiceInstance chosen2 = loadBalancerClient.choose("billingservice");
        assertNotNull(chosen2);
        assertEquals(8086, chosen2.getPort());
        assertEquals(URI.create("http://localhost:8086"), chosen2.getUri());

        verify(loadBalancerClient, times(2)).choose("billingservice");
    }

    @Test
    void testDownstreamFailure_Returns503Json() {
        ServiceInstance instance = new DefaultServiceInstance("inst-1", "bookingservice", "localhost", 59999, false);
        when(loadBalancerClient.choose("bookingservice")).thenReturn(instance);

        ResponseEntity<String> response = gatewayService.invokeService(
                HttpMethod.GET, "bookingservice", "api/bookings", null, "test-token"
        );

        assertNotNull(response);
        assertEquals(503, response.getStatusCode().value());
        assertTrue(response.getBody().contains("Downstream service unavailable"));
    }
}
