package com.smartbiz.core.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbiz.core.domain.repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReleaseBlockerSecurityAndAccountingIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PaymentRepository paymentRepository;

    private record UserSession(String email, String token, String businessId) {}

    private UserSession registerUser(String name, String businessName) throws Exception {
        String email = name.toLowerCase().replace(" ", ".") + "+" + UUID.randomUUID() + "@smartbiz.test";
        String body = businessName == null
                ? """
                  {"fullName": "%s", "email": "%s", "password": "Password123!"}
                  """.formatted(name, email)
                : """
                  {"fullName": "%s", "email": "%s", "password": "Password123!", "businessName": "%s", "stateCode": "MH"}
                  """.formatted(name, email, businessName);

        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        JsonNode biz = json.get("user").get("activeBusinessId");
        return new UserSession(
                email,
                json.get("accessToken").asText(),
                (biz != null && !biz.isNull()) ? biz.asText() : null
        );
    }

    private String loginAndSwitch(String email, String businessId) throws Exception {
        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "Password123!"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        String loginToken = objectMapper.readTree(loginRes.getResponse().getContentAsString())
                .get("accessToken").asText();

        MvcResult switchRes = mockMvc.perform(post("/api/v1/auth/switch-business")
                        .header("Authorization", "Bearer " + loginToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"businessId": "%s"}
                                """.formatted(businessId)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(switchRes.getResponse().getContentAsString())
                .get("accessToken").asText();
    }

    @Test
    void staffCannotSeeCostPriceAcrossAnyEndpointWhileOwnerAndAdminRetainAccess() throws Exception {
        UserSession owner = registerUser("Owner Cost", "CostGuard Retail");
        UserSession admin = registerUser("Admin Cost", null);
        UserSession staff = registerUser("Staff Cost", null);

        mockMvc.perform(post("/api/v1/businesses/" + owner.businessId() + "/members")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "role": "ADMIN"}
                                """.formatted(admin.email())))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/businesses/" + owner.businessId() + "/members")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "role": "STAFF"}
                                """.formatted(staff.email())))
                .andExpect(status().isCreated());

        String adminToken = loginAndSwitch(admin.email(), owner.businessId());
        String staffToken = loginAndSwitch(staff.email(), owner.businessId());

        MvcResult prodRes = mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Margin Sensitive Widget",
                                  "sku": "COST-%s",
                                  "costPrice": 45.50,
                                  "sellingPrice": 100.00,
                                  "taxRatePercent": 18.00,
                                  "taxInclusive": false,
                                  "stockQuantity": 20,
                                  "lowStockThreshold": 5,
                                  "unit": "PCS"
                                }
                                """.formatted(UUID.randomUUID().toString().substring(0, 8))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.costPrice").value(45.5))
                .andReturn();

        String productId = objectMapper.readTree(prodRes.getResponse().getContentAsString())
                .get("id").asText();

        // STAFF: /products, /products/{id}, /pos/products, /inventory, /analytics/inventory must hide cost
        mockMvc.perform(get("/api/v1/products").header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].costPrice").value(nullValue()));

        mockMvc.perform(get("/api/v1/products/" + productId).header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.costPrice").value(nullValue()));

        mockMvc.perform(get("/api/v1/pos/products").header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].costPrice").value(nullValue()));

        mockMvc.perform(get("/api/v1/inventory").header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCostValue").value(nullValue()))
                .andExpect(jsonPath("$.products.content[0].costPrice").value(nullValue()));

        mockMvc.perform(get("/api/v1/analytics/inventory?preset=TODAY")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCostValuation").value(nullValue()))
                .andExpect(jsonPath("$.productsWithCostCount").value(nullValue()))
                .andExpect(jsonPath("$.costValuationCoveragePercent").value(nullValue()));

        // STAFF checkout & draft->issue & invoice detail must redact costPriceSnapshot
        MvcResult checkoutRes = mockMvc.perform(post("/api/v1/pos/checkout")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [{"productId": "%s", "quantity": 2}],
                                  "initialPayment": {"amount": 236.00, "paymentMethod": "CASH"}
                                }
                                """.formatted(productId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items[0].costPriceSnapshot").value(nullValue()))
                .andReturn();
        String checkoutInvoiceId = objectMapper.readTree(checkoutRes.getResponse().getContentAsString())
                .get("id").asText();

        MvcResult draftRes = mockMvc.perform(post("/api/v1/invoices")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "status": "DRAFT",
                                  "items": [{"productId": "%s", "quantity": 1}]
                                }
                                """.formatted(productId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items[0].costPriceSnapshot").value(nullValue()))
                .andReturn();
        String draftInvoiceId = objectMapper.readTree(draftRes.getResponse().getContentAsString())
                .get("id").asText();

        mockMvc.perform(post("/api/v1/invoices/" + draftInvoiceId + "/issue")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].costPriceSnapshot").value(nullValue()));

        mockMvc.perform(get("/api/v1/invoices/" + checkoutInvoiceId)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].costPriceSnapshot").value(nullValue()));

        // ADMIN and OWNER retain full cost visibility including persisted costPriceSnapshot
        for (String privilegedToken : new String[]{adminToken, owner.token()}) {
            mockMvc.perform(get("/api/v1/products").header("Authorization", "Bearer " + privilegedToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].costPrice").value(45.5));

            mockMvc.perform(get("/api/v1/products/" + productId)
                            .header("Authorization", "Bearer " + privilegedToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.costPrice").value(45.5));

            mockMvc.perform(get("/api/v1/pos/products").header("Authorization", "Bearer " + privilegedToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].costPrice").value(45.5));

            mockMvc.perform(get("/api/v1/inventory").header("Authorization", "Bearer " + privilegedToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalCostValue").value(773.5))
                    .andExpect(jsonPath("$.products.content[0].costPrice").value(45.5));

            mockMvc.perform(get("/api/v1/invoices/" + checkoutInvoiceId)
                            .header("Authorization", "Bearer " + privilegedToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[0].costPriceSnapshot").value(45.5));
        }
    }

    @Test
    void cancelledInvoicePreservesHistoricalPaymentWithExplicitStatusAndAnalyticsConsistency() throws Exception {
        UserSession owner = registerUser("Owner Ledger", "LedgerCo");

        MvcResult prodRes = mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Ledger Item",
                                  "sku": "LDG-%s",
                                  "costPrice": 50.00,
                                  "sellingPrice": 100.00,
                                  "taxRatePercent": 18.00,
                                  "taxInclusive": false,
                                  "stockQuantity": 10,
                                  "unit": "PCS"
                                }
                                """.formatted(UUID.randomUUID().toString().substring(0, 8))))
                .andExpect(status().isCreated())
                .andReturn();
        String productId = objectMapper.readTree(prodRes.getResponse().getContentAsString())
                .get("id").asText();

        // Active invoice with initial partial payment + follow-up payment = 236.00 PAID
        MvcResult invRes = mockMvc.perform(post("/api/v1/pos/checkout")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [{"productId": "%s", "quantity": 2}],
                                  "initialPayment": {"amount": 100.00, "paymentMethod": "CASH"}
                                }
                                """.formatted(productId)))
                .andExpect(status().isCreated())
                .andReturn();
        String invoiceId = objectMapper.readTree(invRes.getResponse().getContentAsString())
                .get("id").asText();

        mockMvc.perform(post("/api/v1/invoices/" + invoiceId + "/payments")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount": 136.00, "paymentMethod": "UPI", "referenceCode": "UPI-202"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.invoiceStatus").value("PAID"))
                .andExpect(jsonPath("$.countsTowardActiveCollections").value(true))
                .andExpect(jsonPath("$.refundSupported").value(false))
                .andExpect(jsonPath("$.accountingNote").value(nullValue()));

        mockMvc.perform(get("/api/v1/payments?invoiceId=" + invoiceId)
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].invoiceStatus").value("PAID"))
                .andExpect(jsonPath("$.content[0].countsTowardActiveCollections").value(true))
                .andExpect(jsonPath("$.content[0].refundSupported").value(false));

        mockMvc.perform(get("/api/v1/analytics/overview?preset=TODAY")
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRevenue").value(200.0))
                .andExpect(jsonPath("$.cashCollectedInPeriod").value(236.0));

        long paymentCountBeforeCancel = paymentRepository.findAllByInvoiceIdAndBusinessIdOrderByPaidAtDesc(
                UUID.fromString(invoiceId), UUID.fromString(owner.businessId())
        ).size();
        assertThat(paymentCountBeforeCancel).isEqualTo(2);

        // Cancel paid invoice: must keep historical COMPLETED rows, never synthesize refunds
        mockMvc.perform(post("/api/v1/invoices/" + invoiceId + "/cancel")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason": "Customer returned sealed order"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.paidAmount").value(236.0))
                .andExpect(jsonPath("$.balanceDue").value(0.0))
                .andExpect(jsonPath("$.payments", hasSize(2)))
                .andExpect(jsonPath("$.payments[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$.payments[0].invoiceStatus").value("CANCELLED"))
                .andExpect(jsonPath("$.payments[0].countsTowardActiveCollections").value(false))
                .andExpect(jsonPath("$.payments[0].refundSupported").value(false))
                .andExpect(jsonPath("$.payments[0].accountingNote").isNotEmpty());

        long paymentCountAfterCancel = paymentRepository.findAllByInvoiceIdAndBusinessIdOrderByPaidAtDesc(
                UUID.fromString(invoiceId), UUID.fromString(owner.businessId())
        ).size();
        assertThat(paymentCountAfterCancel).isEqualTo(2);

        // Default payment listing preserves historical rows with clear cancelled metadata
        mockMvc.perform(get("/api/v1/payments?invoiceId=" + invoiceId)
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$.content[0].invoiceStatus").value("CANCELLED"))
                .andExpect(jsonPath("$.content[0].countsTowardActiveCollections").value(false))
                .andExpect(jsonPath("$.content[0].refundSupported").value(false))
                .andExpect(jsonPath("$.content[0].accountingNote").isNotEmpty());

        // Filter excluding cancelled invoices aligns 1:1 with analytics cashCollectedInPeriod
        mockMvc.perform(get("/api/v1/payments?invoiceId=" + invoiceId + "&includeCancelledInvoices=false")
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));

        // Explicit invoiceStatus filters work accurately
        mockMvc.perform(get("/api/v1/payments?invoiceId=" + invoiceId + "&invoiceStatus=CANCELLED")
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)));

        mockMvc.perform(get("/api/v1/payments?invoiceId=" + invoiceId + "&invoiceStatus=PAID")
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));

        // Analytics excludes cancelled invoice revenue and cash collection
        mockMvc.perform(get("/api/v1/analytics/overview?preset=TODAY")
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRevenue").value(0.0))
                .andExpect(jsonPath("$.paidAmount").value(0.0))
                .andExpect(jsonPath("$.cashCollectedInPeriod").value(0.0))
                .andExpect(jsonPath("$.cancelledInvoices").value(1));

        // Duplicate/post-cancel payment attempts must fail with 409 Conflict
        mockMvc.perform(post("/api/v1/invoices/" + invoiceId + "/payments")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount": 10.00, "paymentMethod": "CASH"}
                                """))
                .andExpect(status().isConflict());
    }
}
