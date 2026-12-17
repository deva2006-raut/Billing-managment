package com.smartbiz.core.analytics;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbiz.core.domain.model.Invoice;
import com.smartbiz.core.domain.repository.InvoiceRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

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
class AnalyticsAndExportsIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private InvoiceRepository invoiceRepository;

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
            String sellingPrice,
            String costPrice,
            int stock,
            int threshold,
            String taxRate
    ) throws Exception {
        String costField = costPrice != null ? "\"costPrice\": " + costPrice + "," : "";
        MvcResult res = mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "sku": "%s",
                                  %s
                                  "sellingPrice": %s,
                                  "stockQuantity": %d,
                                  "lowStockThreshold": %d,
                                  "taxRatePercent": %s,
                                  "taxInclusive": false
                                }
                                """.formatted(name, sku, costField, sellingPrice, stock, threshold, taxRate)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText();
    }

    private String createCustomer(String token, String name, String stateCode) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/customers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "%s", "stateCode": "%s", "gstin": "27AABCU9603R1ZM"}
                                """.formatted(name, stateCode)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText();
    }

    @Test
    void analyticsFinancialAccuracyGstInventoryCustomersAndExports() throws Exception {
        UserSession owner = registerUser("Ana Owner", "Analytics Store");

        // Configure business state MH for intra/inter GST test
        mockMvc.perform(put("/api/v1/businesses/" + owner.businessId())
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Analytics Store", "gstin": "27AAECS1234F1Z5", "stateCode": "MH"}
                                """))
                .andExpect(status().isOk());

        String laptop = createProduct(owner.token(), "Laptop", "LP-1", "1000.00", "600.00", 10, 2, "18.00");
        String cable = createProduct(owner.token(), "HDMI Cable", "CB-1", "50.00", "20.00", 3, 5, "12.00");
        // Out of stock product
        createProduct(owner.token(), "Dock", "DK-1", "200.00", "100.00", 0, 2, "18.00");

        String custIntra = createCustomer(owner.token(), "Mumbai Buyer", "MH");
        String custInter = createCustomer(owner.token(), "Delhi Buyer", "DL");

        // 1. Intra-state order 1 (Laptop x2 = 2000 taxable + 360 GST [180 CGST + 180 SGST] = 2360 total, 1000 paid)
        mockMvc.perform(post("/api/v1/pos/checkout")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": "%s",
                                  "items": [{"productId": "%s", "quantity": 2}],
                                  "initialPayment": {"amount": 1000.00, "paymentMethod": "UPI"}
                                }
                                """.formatted(custIntra, laptop)))
                .andExpect(status().isCreated());

        // 2. Intra-state order 2 by SAME customer -> repeat customer (Cable x1 = 50 taxable + 6 GST = 56 total, full paid)
        mockMvc.perform(post("/api/v1/pos/checkout")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": "%s",
                                  "items": [{"productId": "%s", "quantity": 1}],
                                  "initialPayment": {"amount": 56.00, "paymentMethod": "CASH"}
                                }
                                """.formatted(custIntra, cable)))
                .andExpect(status().isCreated());

        // 3. Inter-state walk-in/custInter order (Laptop x1 = 1000 taxable + 180 IGST = 1180 total, unpaid)
        mockMvc.perform(post("/api/v1/pos/checkout")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": "%s",
                                  "items": [{"productId": "%s", "quantity": 1}]
                                }
                                """.formatted(custInter, laptop)))
                .andExpect(status().isCreated());

        // 4. Draft invoice & Cancelled invoice -> must NEVER be counted in revenue!
        mockMvc.perform(post("/api/v1/invoices")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "DRAFT", "items": [{"productId": "%s", "quantity": 1}]}
                                """.formatted(laptop)))
                .andExpect(status().isCreated());

        MvcResult cancelTarget = mockMvc.perform(post("/api/v1/pos/checkout")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items": [{"productId": "%s", "quantity": 1}]}
                                """.formatted(laptop)))
                .andExpect(status().isCreated())
                .andReturn();
        String cancelledId = objectMapper.readTree(cancelTarget.getResponse().getContentAsString()).get("id").asText();
        mockMvc.perform(post("/api/v1/invoices/" + cancelledId + "/cancel")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason": "Voided test order"}
                                """))
                .andExpect(status().isOk());

        // 5. Active expense (300.00) + Cancelled expense (900.00 -> must be excluded!)
        String todayStr = LocalDate.now(ZoneOffset.UTC).toString();
        mockMvc.perform(post("/api/v1/expenses")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category": "Utilities", "title": "Internet Bill", "amount": 300.00, "incurredOn": "%s"}
                                """.formatted(todayStr)))
                .andExpect(status().isCreated());

        MvcResult expToCancel = mockMvc.perform(post("/api/v1/expenses")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category": "Travel", "title": "Mistaken Expense", "amount": 900.00, "incurredOn": "%s"}
                                """.formatted(todayStr)))
                .andExpect(status().isCreated())
                .andReturn();
        String expCancelId = objectMapper.readTree(expToCancel.getResponse().getContentAsString()).get("id").asText();
        mockMvc.perform(post("/api/v1/expenses/" + expCancelId + "/cancel")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason": "Entered in error"}
                                """))
                .andExpect(status().isOk());

        // Verify Overview:
        // Net Revenue = 2000 + 50 + 1000 = 3050.00
        // Tax = 360 + 6 + 180 = 546.00
        // Total Sales = 2360 + 56 + 1180 = 3596.00
        // COGS = (3 * 600) + (1 * 20) = 1820.00
        // Gross Profit = 3050 - 1820 = 1230.00
        // Active Expenses = 300.00 => Net Profit = 1230 - 300 = 930.00
        // Paid = 1056.00, Pending = 3596 - 1056 = 2540.00 (no double counting!)
        mockMvc.perform(get("/api/v1/analytics/overview")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("preset", "THIS_MONTH"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalInvoices").value(3))
                .andExpect(jsonPath("$.cancelledInvoices").value(1))
                .andExpect(jsonPath("$.totalRevenue").value(3050.00))
                .andExpect(jsonPath("$.taxCollected").value(546.00))
                .andExpect(jsonPath("$.totalSales").value(3596.00))
                .andExpect(jsonPath("$.cogs").value(1820.00))
                .andExpect(jsonPath("$.grossProfit").value(1230.00))
                .andExpect(jsonPath("$.totalExpenses").value(300.00))
                .andExpect(jsonPath("$.netProfit").value(930.00))
                .andExpect(jsonPath("$.profitAvailable").value(true))
                .andExpect(jsonPath("$.paidAmount").value(1056.00))
                .andExpect(jsonPath("$.pendingAmount").value(2540.00))
                .andExpect(jsonPath("$.cashCollectedInPeriod").value(1056.00));

        // Verify Profit & Expenses
        mockMvc.perform(get("/api/v1/analytics/profit")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("preset", "THIS_YEAR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profitAvailable").value(true))
                .andExpect(jsonPath("$.costCoveragePercent").value(100.00))
                .andExpect(jsonPath("$.netProfit").value(930.00));

        mockMvc.perform(get("/api/v1/analytics/expenses")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("preset", "THIS_MONTH"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalActiveExpenses").value(300.00))
                .andExpect(jsonPath("$.activeExpenseCount").value(1))
                .andExpect(jsonPath("$.cancelledExpenseCount").value(1))
                .andExpect(jsonPath("$.cancelledExpensesAmount").value(900.00));

        // Verify GST Analytics: CGST 183 (180+3), SGST 183, IGST 180, Total Tax 546
        mockMvc.perform(get("/api/v1/analytics/gst")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("preset", "THIS_MONTH"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoiceCount").value(3))
                .andExpect(jsonPath("$.totalTaxableAmount").value(3050.00))
                .andExpect(jsonPath("$.totalCgstAmount").value(183.00))
                .andExpect(jsonPath("$.totalSgstAmount").value(183.00))
                .andExpect(jsonPath("$.totalIgstAmount").value(180.00))
                .andExpect(jsonPath("$.totalTaxCollected").value(546.00))
                .andExpect(jsonPath("$.rateSlabBreakdown", hasSize(2)));

        // Verify Inventory Analytics:
        // Stock remaining: Laptop 7 (10 - 2 - 1 - 1 + 1 returned), Cable 2 (3 - 1), Dock 0
        // Retail valuation: (7*1000) + (2*50) = 7100.00; Cost valuation: (7*600) + (2*20) = 4240.00
        mockMvc.perform(get("/api/v1/analytics/inventory")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("preset", "THIS_MONTH"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalActiveProducts").value(3))
                .andExpect(jsonPath("$.totalUnitsOnHand").value(9))
                .andExpect(jsonPath("$.lowStockCount").value(1))
                .andExpect(jsonPath("$.outOfStockCount").value(1))
                .andExpect(jsonPath("$.totalRetailValuation").value(7100.00))
                .andExpect(jsonPath("$.totalCostValuation").value(4240.00))
                .andExpect(jsonPath("$.productsWithCostCount").value(3))
                .andExpect(jsonPath("$.costValuationCoveragePercent").value(100.00))
                .andExpect(jsonPath("$.movementDataSufficient").value(true))
                .andExpect(jsonPath("$.fastMovingProducts[0].sku").value("LP-1"));

        // Verify Customer Analytics: Mumbai Buyer repeat (2 orders, 2416.00), Delhi Buyer one-time (1 order, 1180.00)
        mockMvc.perform(get("/api/v1/analytics/customers")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("preset", "THIS_MONTH"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customersWithOrdersInPeriod").value(2))
                .andExpect(jsonPath("$.repeatCustomersCount").value(1))
                .andExpect(jsonPath("$.oneTimeCustomersCount").value(1))
                .andExpect(jsonPath("$.topCustomers.content[0].customerName").value("Mumbai Buyer"))
                .andExpect(jsonPath("$.topCustomers.content[0].totalSpendInPeriod").value(2416.00))
                .andExpect(jsonPath("$.topCustomers.content[0].repeatCustomer").value(true));

        // Verify PDF & XLSX Exports for sales, profit, gst, inventory, expenses, customers
        for (String reportType : new String[]{"sales", "profit", "gst", "inventory", "expenses", "customers"}) {
            MvcResult pdfRes = mockMvc.perform(get("/api/v1/analytics/exports/" + reportType)
                            .header("Authorization", "Bearer " + owner.token())
                            .param("format", "pdf")
                            .param("preset", "THIS_MONTH"))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                    .andReturn();
            String header = new String(pdfRes.getResponse().getContentAsByteArray(), 0, 8, StandardCharsets.ISO_8859_1);
            assertThat(header).startsWith("%PDF-1.4");

            MvcResult xlsxRes = mockMvc.perform(get("/api/v1/analytics/exports/" + reportType)
                            .header("Authorization", "Bearer " + owner.token())
                            .param("format", "xlsx")
                            .param("preset", "THIS_MONTH"))
                    .andExpect(status().isOk())
                    .andReturn();
            Map<String, String> entries = readZipEntries(xlsxRes.getResponse().getContentAsByteArray());
            assertThat(entries).containsKeys(
                    "[Content_Types].xml", "xl/workbook.xml", "xl/worksheets/sheet1.xml"
            );
            if ("expenses".equals(reportType)) {
                assertThat(entries.get("xl/worksheets/sheet1.xml")).contains("Internet Bill");
                assertThat(entries.get("xl/worksheets/sheet1.xml")).doesNotContain("Mistaken Expense");
            }
            if ("gst".equals(reportType)) {
                assertThat(entries.get("xl/worksheets/sheet1.xml")).contains("INV-00001");
            }
        }
    }

    @Test
    void incompleteCostCoverageReturnsProfitUnavailableAndNeverFabricatesZeroCost() throws Exception {
        UserSession owner = registerUser("MissCost Owner", "Coverage Store");

        String priced = createProduct(owner.token(), "With Cost", "WC-9", "100.00", "40.00", 10, 2, "0.00");
        String unpriced = createProduct(owner.token(), "No Cost", "NC-9", "50.00", null, 10, 2, "0.00");

        mockMvc.perform(post("/api/v1/pos/checkout")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [
                                    {"productId": "%s", "quantity": 1},
                                    {"productId": "%s", "quantity": 1}
                                  ]
                                }
                                """.formatted(priced, unpriced)))
                .andExpect(status().isCreated());

        // Later set costPrice on unpriced product -> historical invoice item STILL has null cost_price_snapshot!
        mockMvc.perform(put("/api/v1/products/" + unpriced)
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "No Cost", "sku": "NC-9", "costPrice": 20.00, "sellingPrice": 50.00}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/analytics/profit")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("preset", "THIS_MONTH"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.netRevenue").value(150.00))
                .andExpect(jsonPath("$.profitAvailable").value(false))
                .andExpect(jsonPath("$.costCoveragePercent").value(50.00))
                .andExpect(jsonPath("$.cogs").isEmpty())
                .andExpect(jsonPath("$.grossProfit").isEmpty())
                .andExpect(jsonPath("$.netProfit").isEmpty())
                .andExpect(jsonPath("$.profitUnavailableReason").isNotEmpty());
    }

    @Test
    void dateBoundariesTimezoneRbacAndCrossBusinessIsolation() throws Exception {
        UserSession ownerA = registerUser("Sec OwnerA", "Sec Alpha");
        UserSession staffA = registerUser("Sec StaffA", null);
        UserSession ownerB = registerUser("Sec OwnerB", "Sec Beta");

        mockMvc.perform(post("/api/v1/businesses/" + ownerA.businessId() + "/members")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "role": "STAFF"}
                                """.formatted(staffA.email())))
                .andExpect(status().isCreated());
        String staffToken = loginToken(staffA.email());

        String prodA = createProduct(ownerA.token(), "Alpha Widget", "AL-1", "100.00", "50.00", 10, 2, "0.00");
        MvcResult invRes = mockMvc.perform(post("/api/v1/pos/checkout")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items": [{"productId": "%s", "quantity": 1}]}
                                """.formatted(prodA)))
                .andExpect(status().isCreated())
                .andReturn();
        String invId = objectMapper.readTree(invRes.getResponse().getContentAsString()).get("id").asText();

        // Shift invoice issuedAt to 2026-12-09T20:00:00Z -> Dec 9 in UTC, Dec 10 in Asia/Kolkata (+05:30)
        Invoice inv = invoiceRepository.findById(UUID.fromString(invId)).orElseThrow();
        inv.setIssuedAt(Instant.parse("2026-12-09T20:00:00Z"));
        invoiceRepository.save(inv);

        // In UTC, Dec 10 range sees 0 invoices; in Asia/Kolkata, Dec 10 range sees 1 invoice!
        mockMvc.perform(get("/api/v1/analytics/overview")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .param("preset", "CUSTOM")
                        .param("from", "2026-12-10")
                        .param("to", "2026-12-10")
                        .param("tz", "UTC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalInvoices").value(0));

        mockMvc.perform(get("/api/v1/analytics/overview")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .param("preset", "CUSTOM")
                        .param("from", "2026-12-10")
                        .param("to", "2026-12-10")
                        .param("tz", "Asia/Kolkata"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalInvoices").value(1))
                .andExpect(jsonPath("$.totalSales").value(100.00));

        // Invalid date range & invalid timezone -> 400 Bad Request
        mockMvc.perform(get("/api/v1/analytics/overview")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .param("preset", "CUSTOM")
                        .param("from", "2026-12-12")
                        .param("to", "2026-12-01"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/analytics/overview")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .param("tz", "Invalid/Zone"))
                .andExpect(status().isBadRequest());

        // RBAC: STAFF blocked from financial/profit/tax/customer endpoints and sales export -> 403
        for (String endpoint : new String[]{
                "/api/v1/analytics/overview",
                "/api/v1/analytics/sales",
                "/api/v1/analytics/revenue-trends",
                "/api/v1/analytics/top-products",
                "/api/v1/analytics/profit",
                "/api/v1/analytics/expenses",
                "/api/v1/analytics/gst",
                "/api/v1/analytics/customers",
                "/api/v1/analytics/exports/sales"
        }) {
            mockMvc.perform(get(endpoint)
                            .header("Authorization", "Bearer " + staffToken))
                    .andExpect(status().isForbidden());
        }

        // STAFF allowed on operational /inventory, but cost valuation is withheld (null)
        mockMvc.perform(get("/api/v1/analytics/inventory")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalActiveProducts").value(1))
                .andExpect(jsonPath("$.totalCostValuation").isEmpty())
                .andExpect(jsonPath("$.productsWithCostCount").isEmpty())
                .andExpect(jsonPath("$.costValuationCoveragePercent").isEmpty());

        // Cross-business isolation: Business B sees zero invoices/products from Business A
        mockMvc.perform(get("/api/v1/analytics/overview")
                        .header("Authorization", "Bearer " + ownerB.token())
                        .param("preset", "CUSTOM")
                        .param("from", "2026-12-01")
                        .param("to", "2026-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalInvoices").value(0))
                .andExpect(jsonPath("$.totalSales").value(0));
    }

    private Map<String, String> readZipEntries(byte[] zipBytes) throws Exception {
        Map<String, String> entries = new HashMap<>();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                entries.put(entry.getName(), new String(zis.readAllBytes(), StandardCharsets.UTF_8));
                zis.closeEntry();
            }
        }
        return entries;
    }
}
