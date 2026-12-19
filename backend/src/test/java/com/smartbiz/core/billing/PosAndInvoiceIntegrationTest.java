package com.smartbiz.core.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbiz.core.domain.model.InventoryTransaction;
import com.smartbiz.core.domain.model.InventoryTransactionType;
import com.smartbiz.core.domain.model.Invoice;
import com.smartbiz.core.domain.model.InvoiceItem;
import com.smartbiz.core.domain.model.InvoiceStatus;
import com.smartbiz.core.domain.model.Product;
import com.smartbiz.core.domain.model.SupplyType;
import com.smartbiz.core.domain.repository.InventoryTransactionRepository;
import com.smartbiz.core.domain.repository.ProductRepository;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PosAndInvoiceIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ProductRepository productRepository;
    @Autowired private InventoryTransactionRepository transactionRepository;

    private record UserSession(String email, String token, String businessId) {}

    private UserSession registerUser(String name, String businessName) throws Exception {
        String email = name.toLowerCase().replace(" ", ".") + "+" + UUID.randomUUID() + "@smartbiz.test";
        String body = businessName == null
                ? """
                  {"fullName": "%s", "email": "%s", "password": "Password123!"}
                  """.formatted(name, email)
                : """
                  {"fullName": "%s", "email": "%s", "password": "Password123!", "businessName": "%s"}
                  """.formatted(name, email, businessName);

        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        String token = json.get("accessToken").asText();
        JsonNode bizNode = json.get("user").get("activeBusinessId");
        String businessId = (bizNode != null && !bizNode.isNull()) ? bizNode.asText() : null;
        return new UserSession(email, token, businessId);
    }

    private String loginToken(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "Password123!"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private String createProduct(
            String token,
            String name,
            String sku,
            String price,
            int stock,
            String taxRate,
            boolean taxInclusive
    ) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "sku": "%s",
                                  "sellingPrice": %s,
                                  "costPrice": 5.00,
                                  "stockQuantity": %d,
                                  "lowStockThreshold": 2,
                                  "taxRatePercent": %s,
                                  "taxInclusive": %s
                                }
                                """.formatted(name, sku, price, stock, taxRate, taxInclusive)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private String createCustomer(String token, String name, String stateCode) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/customers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "%s", "stateCode": "%s", "gstin": "27AABCU9603R1ZM"}
                                """.formatted(name, stateCode)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    @Test
    void multiItemCheckoutTaxCalculationSnapshotsAndIdempotency() throws Exception {
        UserSession owner = registerUser("POS Owner", "GST Retail");

        // Configure business stateCode = MH and GSTIN
        mockMvc.perform(put("/api/v1/businesses/" + owner.businessId())
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "GST Retail",
                                  "invoicePrefix": "INV",
                                  "gstin": "27AAECS1234F1Z5",
                                  "stateCode": "MH",
                                  "address": "Mumbai, India"
                                }
                                """))
                .andExpect(status().isOk());

        // Product 1: 100.00 exclusive 18% GST, stock 20
        String p1 = createProduct(owner.token(), "Keyboard", "KB-01", "100.00", 20, "18.00", false);
        // Product 2: 118.00 inclusive 18% GST, stock 15
        String p2 = createProduct(owner.token(), "Mouse", "MS-01", "118.00", 15, "18.00", true);

        String intraCustomer = createCustomer(owner.token(), "Local Buyer", "MH");
        String interCustomer = createCustomer(owner.token(), "Outstate Buyer", "DL");

        // 1. Intra-state checkout with line discount & partial payment + idempotency key
        String idemKey = "pos-" + UUID.randomUUID();
        MvcResult checkout1 = mockMvc.perform(post("/api/v1/pos/checkout")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": "%s",
                                  "idempotencyKey": "%s",
                                  "items": [
                                    {"productId": "%s", "quantity": 2, "discountAmount": 0.00},
                                    {"productId": "%s", "quantity": 1, "discountAmount": 0.00}
                                  ],
                                  "initialPayment": {
                                    "amount": 200.00,
                                    "paymentMethod": "UPI",
                                    "referenceCode": "UPI-9901"
                                  }
                                }
                                """.formatted(intraCustomer, idemKey, p1, p2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.invoiceNumber").value("INV-00001"))
                .andExpect(jsonPath("$.supplyType").value("INTRA_STATE"))
                .andExpect(jsonPath("$.status").value("PARTIALLY_PAID"))
                .andExpect(jsonPath("$.taxableAmount").value(300.00))
                .andExpect(jsonPath("$.cgstAmount").value(27.00))
                .andExpect(jsonPath("$.sgstAmount").value(27.00))
                .andExpect(jsonPath("$.igstAmount").value(0.00))
                .andExpect(jsonPath("$.taxAmount").value(54.00))
                .andExpect(jsonPath("$.totalAmount").value(354.00))
                .andExpect(jsonPath("$.paidAmount").value(200.00))
                .andExpect(jsonPath("$.balanceDue").value(154.00))
                .andExpect(jsonPath("$.stockDeducted").value(true))
                .andReturn();

        String invoiceId = objectMapper.readTree(checkout1.getResponse().getContentAsString()).get("id").asText();

        // Duplicate submission with SAME idempotencyKey must return same invoice and NOT deduct stock twice
        mockMvc.perform(post("/api/v1/pos/checkout")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": "%s",
                                  "idempotencyKey": "%s",
                                  "items": [
                                    {"productId": "%s", "quantity": 2, "discountAmount": 0.00},
                                    {"productId": "%s", "quantity": 1, "discountAmount": 0.00}
                                  ]
                                }
                                """.formatted(intraCustomer, idemKey, p1, p2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(invoiceId))
                .andExpect(jsonPath("$.invoiceNumber").value("INV-00001"));

        assertThat(productRepository.findById(UUID.fromString(p1)).orElseThrow().getStockQuantity()).isEqualTo(18);
        assertThat(productRepository.findById(UUID.fromString(p2)).orElseThrow().getStockQuantity()).isEqualTo(14);

        // Overpayment rejected -> 400
        mockMvc.perform(post("/api/v1/invoices/" + invoiceId + "/payments")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount": 200.00, "paymentMethod": "CASH"}
                                """))
                .andExpect(status().isBadRequest());

        // Complete remaining balance 154.00 -> status PAID
        mockMvc.perform(post("/api/v1/invoices/" + invoiceId + "/payments")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount": 154.00, "paymentMethod": "CARD", "referenceCode": "POS-44"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(154.00));

        mockMvc.perform(get("/api/v1/invoices/" + invoiceId)
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.balanceDue").value(0.00))
                .andExpect(jsonPath("$.payments", hasSize(2)));

        // Mutate product price & tax rate; historical invoice snapshot must stay unchanged
        mockMvc.perform(put("/api/v1/products/" + p1)
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Keyboard Pro",
                                  "sku": "KB-01",
                                  "sellingPrice": 500.00,
                                  "taxRatePercent": 28.00
                                }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/invoices/" + invoiceId)
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(354.00))
                .andExpect(jsonPath("$.items[0].productName").value("Keyboard"))
                .andExpect(jsonPath("$.items[0].unitPrice").value(100.00));

        // 2. Inter-state checkout -> IGST only
        mockMvc.perform(post("/api/v1/pos/checkout")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": "%s",
                                  "items": [{"productId": "%s", "quantity": 1}]
                                }
                                """.formatted(interCustomer, p1)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.invoiceNumber").value("INV-00002"))
                .andExpect(jsonPath("$.supplyType").value("INTER_STATE"))
                .andExpect(jsonPath("$.cgstAmount").value(0.00))
                .andExpect(jsonPath("$.sgstAmount").value(0.00))
                .andExpect(jsonPath("$.igstAmount").value(140.00))
                .andExpect(jsonPath("$.totalAmount").value(640.00));

        // 3. PDF Generation
        MvcResult pdfResult = mockMvc.perform(get("/api/v1/invoices/" + invoiceId + "/pdf")
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn();
        String pdfHeader = new String(pdfResult.getResponse().getContentAsByteArray(), 0, 8, StandardCharsets.ISO_8859_1);
        assertThat(pdfHeader).startsWith("%PDF-1.4");
    }

    @Test
    void insufficientStockRollbackInvoiceCancellationDraftIssueAndAuth() throws Exception {
        UserSession ownerA = registerUser("Bill OwnerA", "Alpha POS");
        UserSession staffA = registerUser("Bill StaffA", null);
        UserSession ownerB = registerUser("Bill OwnerB", "Beta POS");

        mockMvc.perform(post("/api/v1/businesses/" + ownerA.businessId() + "/members")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "role": "STAFF"}
                                """.formatted(staffA.email())))
                .andExpect(status().isCreated());
        String staffToken = loginToken(staffA.email());

        String p1 = createProduct(ownerA.token(), "Item One", "IT-1", "50.00", 10, "10.00", false);
        String p2 = createProduct(ownerA.token(), "Item Two", "IT-2", "20.00", 2, "10.00", false);

        // STAFF cannot apply discount -> 403 Forbidden
        mockMvc.perform(post("/api/v1/pos/checkout")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "discountAmount": 5.00,
                                  "items": [{"productId": "%s", "quantity": 1}]
                                }
                                """.formatted(p1)))
                .andExpect(status().isForbidden());

        // Multi-item checkout where p2 has insufficient stock -> entire transaction rolls back (p1 remains 10)
        mockMvc.perform(post("/api/v1/pos/checkout")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [
                                    {"productId": "%s", "quantity": 3},
                                    {"productId": "%s", "quantity": 5}
                                  ]
                                }
                                """.formatted(p1, p2)))
                .andExpect(status().isConflict());

        assertThat(productRepository.findById(UUID.fromString(p1)).orElseThrow().getStockQuantity()).isEqualTo(10);
        assertThat(productRepository.findById(UUID.fromString(p2)).orElseThrow().getStockQuantity()).isEqualTo(2);

        // DRAFT invoice does NOT deduct stock until issued
        MvcResult draftRes = mockMvc.perform(post("/api/v1/invoices")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "status": "DRAFT",
                                  "items": [{"productId": "%s", "quantity": 4}]
                                }
                                """.formatted(p1)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.stockDeducted").value(false))
                .andReturn();
        String draftId = objectMapper.readTree(draftRes.getResponse().getContentAsString()).get("id").asText();
        assertThat(productRepository.findById(UUID.fromString(p1)).orElseThrow().getStockQuantity()).isEqualTo(10);

        // Issue DRAFT invoice -> stock becomes 6
        mockMvc.perform(post("/api/v1/invoices/" + draftId + "/issue")
                        .header("Authorization", "Bearer " + ownerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ISSUED"))
                .andExpect(jsonPath("$.stockDeducted").value(true));
        assertThat(productRepository.findById(UUID.fromString(p1)).orElseThrow().getStockQuantity()).isEqualTo(6);

        // STAFF cannot cancel invoice -> 403
        mockMvc.perform(post("/api/v1/invoices/" + draftId + "/cancel")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason": "Customer changed mind"}
                                """))
                .andExpect(status().isForbidden());

        // Cross-business B cannot access or cancel Business A invoice -> 404
        mockMvc.perform(get("/api/v1/invoices/" + draftId)
                        .header("Authorization", "Bearer " + ownerB.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/invoices/" + draftId + "/pdf")
                        .header("Authorization", "Bearer " + ownerB.token()))
                .andExpect(status().isNotFound());

        // OWNER cancels invoice -> stock restored to 10 & RETURN ledger recorded
        mockMvc.perform(post("/api/v1/invoices/" + draftId + "/cancel")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason": "Order voided before dispatch"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.stockDeducted").value(false));

        assertThat(productRepository.findById(UUID.fromString(p1)).orElseThrow().getStockQuantity()).isEqualTo(10);
        List<InventoryTransaction> txList = transactionRepository
                .findAllByBusinessIdAndProductIdOrderByCreatedAtDesc(
                        UUID.fromString(ownerA.businessId()), UUID.fromString(p1));
        assertThat(txList.stream().anyMatch(t -> t.getTransactionType() == InventoryTransactionType.RETURN)).isTrue();
    }

    @Test
    void concurrentCheckoutsProduceUniqueSequentialNumbersAndAccurateStock() throws Exception {
        UserSession owner = registerUser("Conc POS", "Parallel Mart");
        String p1 = createProduct(owner.token(), "Fast Mover", "FM-01", "25.00", 50, "0.00", false);

        int threads = 6;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(executor.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                MvcResult res = mockMvc.perform(post("/api/v1/pos/checkout")
                                .header("Authorization", "Bearer " + owner.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"items": [{"productId": "%s", "quantity": 3}]}
                                        """.formatted(p1)))
                        .andExpect(status().isCreated())
                        .andReturn();
                return objectMapper.readTree(res.getResponse().getContentAsString()).get("invoiceNumber").asText();
            }));
        }

        ready.await(5, TimeUnit.SECONDS);
        start.countDown();

        Set<String> invoiceNumbers = new HashSet<>();
        for (Future<String> future : futures) {
            invoiceNumbers.add(future.get(15, TimeUnit.SECONDS));
        }
        executor.shutdown();

        assertThat(invoiceNumbers).hasSize(threads);
        Product updated = productRepository.findById(UUID.fromString(p1)).orElseThrow();
        assertThat(updated.getStockQuantity()).isEqualTo(50 - (threads * 3));
    }

    @Test
    void costPriceSnapshotCapturedAtSaleAndImmutableWhenProductCostChanges() throws Exception {
        UserSession owner = registerUser("Cost Snap", "Margin Mart");
        String withCost = createProduct(owner.token(), "With Cost", "WC-01", "50.00", 10, "0.00", false);

        // Create product without costPrice -> must remain null in invoice item snapshot
        MvcResult noCostRes = mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "No Cost",
                                  "sku": "NC-01",
                                  "sellingPrice": 30.00,
                                  "stockQuantity": 10
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String withoutCost = objectMapper.readTree(noCostRes.getResponse().getContentAsString()).get("id").asText();

        MvcResult checkoutRes = mockMvc.perform(post("/api/v1/pos/checkout")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [
                                    {"productId": "%s", "quantity": 1},
                                    {"productId": "%s", "quantity": 1}
                                  ]
                                }
                                """.formatted(withCost, withoutCost)))
                .andExpect(status().isCreated())
                .andReturn();

        String invoiceId = objectMapper.readTree(checkoutRes.getResponse().getContentAsString()).get("id").asText();

        // Update current product costs afterwards
        mockMvc.perform(put("/api/v1/products/" + withCost)
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "With Cost", "sku": "WC-01", "costPrice": 25.00, "sellingPrice": 50.00}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/products/" + withoutCost)
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "No Cost", "sku": "NC-01", "costPrice": 12.00, "sellingPrice": 30.00}
                                """))
                .andExpect(status().isOk());

        // Historical invoice item snapshots must retain original 5.00 and null respectively
        MvcResult fetched = mockMvc.perform(get("/api/v1/invoices/" + invoiceId)
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode items = objectMapper.readTree(fetched.getResponse().getContentAsString()).get("items");
        JsonNode wcItem = items.get(0).get("sku").asText().equals("WC-01") ? items.get(0) : items.get(1);
        JsonNode ncItem = items.get(0).get("sku").asText().equals("NC-01") ? items.get(0) : items.get(1);
        assertThat(wcItem.get("costPriceSnapshot").decimalValue()).isEqualByComparingTo("5.00");
        assertThat(ncItem.get("costPriceSnapshot").isNull()).isTrue();
    }

    @Test
    void discountAllocationOverflowAndMultiPagePdfAreSafe() throws Exception {
        UserSession owner = registerUser("Edge Owner", "Edge Store");

        // Reject excessive line quantity > 1,000,000 cleanly (400)
        String pA = createProduct(owner.token(), "Item A", "EDGE-A", "10.00", 10, "0.00", false);
        String pPenny = createProduct(owner.token(), "Penny Item", "EDGE-P", "0.01", 10, "0.00", false);
        mockMvc.perform(post("/api/v1/pos/checkout")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items": [{"productId": "%s", "quantity": 1000001}]}
                                """.formatted(pA)))
                .andExpect(status().isBadRequest());

        // Proportional discount rounding when last line net is smaller than earlier rounding delta ([10.00, 10.00, 10.00, 0.01], discount=29.00)
        String pB = createProduct(owner.token(), "Item B", "EDGE-B", "10.00", 10, "0.00", false);
        String pC = createProduct(owner.token(), "Item C", "EDGE-C", "10.00", 10, "0.00", false);
        mockMvc.perform(post("/api/v1/pos/checkout")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "discountAmount": 29.00,
                                  "items": [
                                    {"productId": "%s", "quantity": 1},
                                    {"productId": "%s", "quantity": 1},
                                    {"productId": "%s", "quantity": 1},
                                    {"productId": "%s", "quantity": 1}
                                  ]
                                }
                                """.formatted(pA, pB, pC, pPenny)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(1.01))
                .andExpect(jsonPath("$.items[3].lineTotal").value(0.00));

        // Direct multi-page PDF check (60 distinct line items -> Page 2 + GRAND TOTAL still present)
        Invoice bigInvoice = new Invoice();
        bigInvoice.setInvoiceNumber("INV-BIG-001");
        bigInvoice.setStatus(InvoiceStatus.ISSUED);
        bigInvoice.setSupplyType(SupplyType.INTRA_STATE);
        bigInvoice.setIssuedAt(Instant.now());
        bigInvoice.setCurrencyCode("USD");
        bigInvoice.setSubtotal(new BigDecimal("600.00"));
        bigInvoice.setDiscountAmount(BigDecimal.ZERO);
        bigInvoice.setTaxableAmount(new BigDecimal("600.00"));
        bigInvoice.setCgstAmount(BigDecimal.ZERO);
        bigInvoice.setSgstAmount(BigDecimal.ZERO);
        bigInvoice.setIgstAmount(BigDecimal.ZERO);
        bigInvoice.setTaxAmount(BigDecimal.ZERO);
        bigInvoice.setTotalAmount(new BigDecimal("600.00"));
        bigInvoice.setPaidAmount(BigDecimal.ZERO);
        bigInvoice.setBalanceDue(new BigDecimal("600.00"));
        List<InvoiceItem> bigItems = new ArrayList<>();
        for (int i = 1; i <= 60; i++) {
            InvoiceItem li = new InvoiceItem();
            li.setProductNameSnapshot("Bulk Line " + i);
            li.setQuantity(1);
            li.setUnitPriceSnapshot(new BigDecimal("10.00"));
            li.setTaxRatePercent(BigDecimal.ZERO);
            li.setTaxAmount(BigDecimal.ZERO);
            li.setLineTotal(new BigDecimal("10.00"));
            bigItems.add(li);
        }
        byte[] multiPdf = new InvoicePdfGenerator().render(bigInvoice, bigItems);
        assertThat(new String(multiPdf, 0, 8, StandardCharsets.ISO_8859_1)).startsWith("%PDF-1.4");
        try (PDDocument document = Loader.loadPDF(multiPdf)) {
            String pdfText = new PDFTextStripper().getText(document);
            assertThat(pdfText).contains("Page 2 of 2");
            assertThat(pdfText).contains("GRAND TOTAL:");
        }
    }
}
