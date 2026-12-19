package com.smartbiz.core.billing;

import com.smartbiz.core.analytics.export.ReportPdfGenerator;
import com.smartbiz.core.analytics.export.ReportTableModel;
import com.smartbiz.core.domain.model.Invoice;
import com.smartbiz.core.domain.model.InvoiceItem;
import com.smartbiz.core.domain.model.InvoiceStatus;
import com.smartbiz.core.domain.model.SupplyType;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PdfUnicodeSupportTest {

    @Test
    void invoicePdfEmbedsUnicodeFontAndRendersHindiMarathiAndRupee() throws Exception {
        Invoice invoice = new Invoice();
        invoice.setInvoiceNumber("INV-UNICODE-001");
        invoice.setStatus(InvoiceStatus.ISSUED);
        invoice.setSupplyType(SupplyType.INTRA_STATE);
        invoice.setIssuedAt(Instant.parse("2026-12-18T10:00:00Z"));
        invoice.setCurrencyCode("INR");
        invoice.setBusinessNameSnapshot("श्री गणेश ट्रेडर्स");
        invoice.setCustomerNameSnapshot("मराठी ग्राहक ₹");
        invoice.setSubtotal(new BigDecimal("1234.00"));
        invoice.setDiscountAmount(BigDecimal.ZERO);
        invoice.setTaxableAmount(new BigDecimal("1234.00"));
        invoice.setCgstAmount(BigDecimal.ZERO);
        invoice.setSgstAmount(BigDecimal.ZERO);
        invoice.setIgstAmount(BigDecimal.ZERO);
        invoice.setTaxAmount(BigDecimal.ZERO);
        invoice.setTotalAmount(new BigDecimal("1234.00"));
        invoice.setPaidAmount(BigDecimal.ZERO);
        invoice.setBalanceDue(new BigDecimal("1234.00"));

        InvoiceItem item = new InvoiceItem();
        item.setProductNameSnapshot("हिन्दी उत्पाद ₹");
        item.setQuantity(2);
        item.setUnitPriceSnapshot(new BigDecimal("617.00"));
        item.setTaxRatePercent(BigDecimal.ZERO);
        item.setTaxAmount(BigDecimal.ZERO);
        item.setLineTotal(new BigDecimal("1234.00"));

        byte[] pdf = new InvoicePdfGenerator().render(invoice, List.of(item));
        assertThat(new String(pdf, 0, 8, StandardCharsets.ISO_8859_1)).startsWith("%PDF-1.4");
        assertThat(new String(pdf, StandardCharsets.ISO_8859_1))
                .contains("FontFile2")
                .contains("Mukta");

        String text = extractText(pdf);
        assertThat(text)
                .contains("श्री गणेश ट्रेडर्स")
                .contains("मराठी ग्राहक ₹")
                .contains("हिन्दी उत्पाद ₹")
                .contains("GRAND TOTAL:")
                .contains("1234.00")
                .contains("₹");
    }

    @Test
    void reportPdfRendersHindiMarathiAndRupee() throws Exception {
        ReportTableModel model = new ReportTableModel(
                "Sales",
                "स्मार्टबिझ विक्री अहवाल",
                "ग्राहक: मराठी ₹",
                List.of("ग्राहक", "रक्कम"),
                List.of(List.of("हिन्दी ग्राहक", "₹१२३४.००")),
                List.of("एकूण विक्री: ₹1234.00")
        );

        byte[] pdf = new ReportPdfGenerator().render(model);
        assertThat(new String(pdf, 0, 8, StandardCharsets.ISO_8859_1)).startsWith("%PDF-1.4");
        assertThat(new String(pdf, StandardCharsets.ISO_8859_1))
                .contains("FontFile2")
                .contains("Mukta");

        String text = extractText(pdf);
        assertThat(text)
                .contains("स्मार्टबिझ विक्री अहवाल")
                .contains("ग्राहक: मराठी ₹")
                .contains("हिन्दी ग्राहक")
                .contains("₹१२३४.००")
                .contains("एकूण विक्री: ₹1234.00");
    }

    @Test
    void invoicePdfRepeatsTableHeaderOnContinuationPages() throws Exception {
        Invoice invoice = new Invoice();
        invoice.setInvoiceNumber("INV-MULTI-001");
        invoice.setStatus(InvoiceStatus.ISSUED);
        invoice.setSupplyType(SupplyType.INTRA_STATE);
        invoice.setIssuedAt(Instant.parse("2026-12-18T10:00:00Z"));
        invoice.setCurrencyCode("USD");
        invoice.setSubtotal(new BigDecimal("550.00"));
        invoice.setDiscountAmount(BigDecimal.ZERO);
        invoice.setTaxableAmount(new BigDecimal("550.00"));
        invoice.setCgstAmount(BigDecimal.ZERO);
        invoice.setSgstAmount(BigDecimal.ZERO);
        invoice.setIgstAmount(BigDecimal.ZERO);
        invoice.setTaxAmount(BigDecimal.ZERO);
        invoice.setTotalAmount(new BigDecimal("550.00"));
        invoice.setPaidAmount(BigDecimal.ZERO);
        invoice.setBalanceDue(new BigDecimal("550.00"));

        List<InvoiceItem> items = new ArrayList<>();
        for (int i = 1; i <= 60; i++) {
            InvoiceItem item = new InvoiceItem();
            item.setProductNameSnapshot("Bulk Line " + i);
            item.setQuantity(1);
            item.setUnitPriceSnapshot(new BigDecimal("10.00"));
            item.setTaxRatePercent(BigDecimal.ZERO);
            item.setTaxAmount(BigDecimal.ZERO);
            item.setLineTotal(new BigDecimal("10.00"));
            items.add(item);
        }

        byte[] pdf = new InvoicePdfGenerator().render(invoice, items);
        String text = extractText(pdf);
        assertThat(text)
                .contains("Page 1 of 2")
                .contains("Page 2 of 2")
                .contains("GRAND TOTAL:");
        assertThat(countOccurrences(text, "GST%")).isGreaterThanOrEqualTo(2);
        assertThat(countOccurrences(text, "TOTAL")).isGreaterThanOrEqualTo(2);
    }

    @Test
    void reportPdfRepeatsTableHeaderOnContinuationPages() throws Exception {
        List<List<Object>> rows = new ArrayList<>();
        for (int i = 1; i <= 60; i++) {
            rows.add(List.of("हिन्दी ग्राहक " + i, "₹" + (100 + i) + ".00"));
        }
        ReportTableModel model = new ReportTableModel(
                "Sales",
                "स्मार्टबिझ विक्री अहवाल",
                "ग्राहक: मराठी ₹",
                List.of("ग्राहक", "रक्कम"),
                rows,
                List.of("एकूण विक्री: ₹1234.00")
        );

        byte[] pdf = new ReportPdfGenerator().render(model);
        String text = extractText(pdf);
        assertThat(text)
                .contains("Page 1 of 2")
                .contains("Page 2 of 2")
                .contains("हिन्दी ग्राहक 60");
        assertThat(countOccurrences(text, "रक्कम")).isGreaterThanOrEqualTo(2);
    }

    private int countOccurrences(String text, String needle) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(needle, index)) >= 0) {
            count++;
            index += needle.length();
        }
        return count;
    }

    private String extractText(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(document);
        }
    }
}
