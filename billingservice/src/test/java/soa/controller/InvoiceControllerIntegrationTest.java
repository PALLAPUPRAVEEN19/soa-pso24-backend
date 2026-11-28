package soa.controller;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import soa.dto.BillDTO;
import soa.entity.Bill;
import soa.entity.Invoice;
import soa.repository.BillRepository;
import soa.repository.InvoiceRepository;
import soa.service.BillingService;
import soa.service.InvoiceService;
import soa.util.JwtUtil;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class InvoiceControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    @MockitoBean
    private BillingService billingService;

    @MockitoBean
    private InvoiceService invoiceService;

    @MockitoBean
    private BillRepository billRepository;

    @MockitoBean
    private InvoiceRepository invoiceRepository;

    private final String secret = "mysecretkeymysecretkeymysecretkey";

    @Test
    void testGetAllBills_WithoutToken_ReturnsUnauthorizedJson() throws Exception {
        mockMvc.perform(get("/api/bills"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Unauthorized")));
    }

    @Test
    void testGetAllBills_WithMalformedToken_ReturnsUnauthorizedJson() throws Exception {
        mockMvc.perform(get("/api/bills")
                        .header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Unauthorized")));
    }

    @Test
    void testGetAllBills_WithExpiredToken_ReturnsUnauthorizedJson() throws Exception {
        String expiredToken = Jwts.builder()
                .setSubject("user@example.com")
                .claim("role", "CUSTOMER")
                .setIssuedAt(new Date(System.currentTimeMillis() - 100_000))
                .setExpiration(new Date(System.currentTimeMillis() - 10_000))
                .signWith(Keys.hmacShaKeyFor(secret.getBytes()), SignatureAlgorithm.HS256)
                .compact();

        mockMvc.perform(get("/api/bills")
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Unauthorized")));
    }

    @Test
    void testGetAllBills_WithValidToken_ReturnsSuccess() throws Exception {
        String token = jwtUtil.generateToken("accountant@example.com", "ADMIN");
        when(billingService.getAllBills(any(), any(), any())).thenReturn(List.of());

        mockMvc.perform(get("/api/bills")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testCreateBill_CustomerRole_ReturnsForbiddenJson() throws Exception {
        String customerToken = jwtUtil.generateToken("customer@example.com", "CUSTOMER");
        String payload = """
                {
                    "vehicleNumber": "KA-01-1234",
                    "amount": 250.00
                }
                """;

        mockMvc.perform(post("/api/bills")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Forbidden")));
    }

    @Test
    void testCreateBill_TechnicianRole_ReturnsCreatedJson() throws Exception {
        String techToken = jwtUtil.generateToken("tech@example.com", "TECHNICIAN");
        Bill bill = new Bill();
        bill.setBillId(101L);
        bill.setBookingId(10L);
        bill.setVehicleNumber("KA-01-1234");
        bill.setAmount(new BigDecimal("250.00"));

        when(billingService.createBill(any(BillDTO.class))).thenReturn(bill);

        String payload = """
                {
                    "bookingId": 10,
                    "vehicleNumber": "KA-01-1234",
                    "amount": 250.00
                }
                """;

        mockMvc.perform(post("/api/bills")
                        .header("Authorization", "Bearer " + techToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.billId").value(101L));
    }

    @Test
    void testCreateBill_ValidationFailure_BlankVehicleNumber_Returns400() throws Exception {
        String techToken = jwtUtil.generateToken("tech@example.com", "TECHNICIAN");
        String payload = """
                {
                    "bookingId": 10,
                    "vehicleNumber": "   ",
                    "amount": 250.00
                }
                """;

        mockMvc.perform(post("/api/bills")
                        .header("Authorization", "Bearer " + techToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data.vehicleNumber").exists());
    }

    @Test
    void testCreateBill_ValidationFailure_NegativeAmount_Returns400() throws Exception {
        String techToken = jwtUtil.generateToken("tech@example.com", "TECHNICIAN");
        String payload = """
                {
                    "bookingId": 10,
                    "vehicleNumber": "KA-01-1234",
                    "amount": -50.00
                }
                """;

        mockMvc.perform(post("/api/bills")
                        .header("Authorization", "Bearer " + techToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data.amount").exists());
    }

    @Test
    void testUpdateStatus_CustomerRole_ReturnsForbiddenJson() throws Exception {
        String customerToken = jwtUtil.generateToken("customer@example.com", "CUSTOMER");
        String payload = """
                {
                    "status": "PAID"
                }
                """;

        mockMvc.perform(put("/api/bills/101/status")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Forbidden")));
    }

    @Test
    void testUpdateStatus_AdminRole_ReturnsSuccessJson() throws Exception {
        String adminToken = jwtUtil.generateToken("admin@example.com", "ADMIN");
        Bill bill = new Bill();
        bill.setBillId(101L);
        bill.setStatus("PAID");

        when(billingService.updateBillStatus(eq(101L), eq("PAID"))).thenReturn(bill);

        String payload = """
                {
                    "status": "PAID"
                }
                """;

        mockMvc.perform(put("/api/bills/101/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("PAID"));
    }

    @Test
    void testGenerateInvoice_CustomerRole_ReturnsForbiddenJson() throws Exception {
        String customerToken = jwtUtil.generateToken("customer@example.com", "CUSTOMER");

        mockMvc.perform(post("/api/invoices/generate/10")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("Forbidden")));
    }

    @Test
    void testGenerateInvoice_TechnicianRole_ReturnsCreatedJson() throws Exception {
        String techToken = jwtUtil.generateToken("tech@example.com", "TECHNICIAN");
        Invoice invoice = new Invoice();
        invoice.setInvoiceId(200L);
        invoice.setStatus("GENERATED");

        when(invoiceService.generateInvoice(eq(10L), anyString())).thenReturn(invoice);

        mockMvc.perform(post("/api/invoices/generate/10")
                        .header("Authorization", "Bearer " + techToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.invoiceId").value(200L));
    }
}
