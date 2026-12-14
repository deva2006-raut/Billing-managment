package com.smartbiz.core.billing;

import com.smartbiz.core.domain.model.Invoice;
import com.smartbiz.core.domain.model.InvoiceItem;
import com.smartbiz.core.domain.model.SupplyType;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Dependency-free PDF 1.4 generator producing standards-compliant printable tax invoices
 * directly from persisted invoice snapshots.
 */
@Component
public class InvoicePdfGenerator {

    private static final int LINES_PER_PAGE = 48;
    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'").withZone(ZoneOffset.UTC);

    public byte[] render(Invoice invoice, List<InvoiceItem> items) {
        List<String> allLines = buildInvoiceLines(invoice, items);
        List<List<String>> pages = new ArrayList<>();
        for (int i = 0; i < allLines.size(); i += LINES_PER_PAGE) {
            pages.add(allLines.subList(i, Math.min(i + LINES_PER_PAGE, allLines.size())));
        }
        if (pages.isEmpty()) {
            pages.add(List.of("SMARTBIZ TAX INVOICE", "No lines."));
        }
        return assembleMultiPagePdf(pages);
    }

    private List<String> buildInvoiceLines(Invoice invoice, List<InvoiceItem> items) {
        List<String> lines = new ArrayList<>();
        String currency = invoice.getCurrencyCode() != null ? invoice.getCurrencyCode() : "USD";

        lines.add("==========================================================================");
        lines.add("SMARTBIZ TAX INVOICE");
        lines.add("==========================================================================");
        lines.add("Business: " + safe(invoice.getBusinessNameSnapshot(), "SmartBiz Merchant"));
        if (hasText(invoice.getBusinessGstinSnapshot())) {
            lines.add("Business GSTIN: " + invoice.getBusinessGstinSnapshot()
                    + (hasText(invoice.getBusinessStateSnapshot())
                    ? " | State: " + invoice.getBusinessStateSnapshot()
                    : ""));
        }
        if (hasText(invoice.getBusinessAddressSnapshot())) {
            lines.add("Address: " + truncate(invoice.getBusinessAddressSnapshot(), 74));
        }
        lines.add("--------------------------------------------------------------------------");
        lines.add("Invoice No: " + invoice.getInvoiceNumber() + "   | Status: " + invoice.getStatus());
        lines.add("Issued At : " + DATE_FMT.format(invoice.getIssuedAt())
                + " | Supply: " + invoice.getSupplyType());
        lines.add("Customer  : " + safe(invoice.getCustomerNameSnapshot(), "Walk-in Customer"));
        if (hasText(invoice.getCustomerGstinSnapshot())) {
            lines.add("Cust GSTIN: " + invoice.getCustomerGstinSnapshot()
                    + (hasText(invoice.getCustomerStateSnapshot())
                    ? " | State: " + invoice.getCustomerStateSnapshot()
                    : ""));
        }
        if (hasText(invoice.getCustomerPhoneSnapshot()) || hasText(invoice.getCustomerEmailSnapshot())) {
            lines.add("Contact   : " + safe(invoice.getCustomerPhoneSnapshot(), "-")
                    + " | " + safe(invoice.getCustomerEmailSnapshot(), "-"));
        }
        lines.add("--------------------------------------------------------------------------");
        lines.add(String.format("%-26s %4s %10s %7s %10s %11s",
                "ITEM", "QTY", "PRICE", "GST%", "TAX", "TOTAL"));
        lines.add("--------------------------------------------------------------------------");

        for (InvoiceItem item : items) {
            String title = truncate(item.getProductNameSnapshot(), 26);
            lines.add(String.format("%-26s %4d %10s %6s%% %10s %11s",
                    title,
                    item.getQuantity(),
                    fmt(item.getUnitPriceSnapshot()),
                    fmt(item.getTaxRatePercent()),
                    fmt(item.getTaxAmount()),
                    fmt(item.getLineTotal())));
        }

        lines.add("--------------------------------------------------------------------------");
        lines.add(String.format("%-48s %10s %s", "Subtotal (Gross):", fmt(invoice.getSubtotal()), currency));
        lines.add(String.format("%-48s %10s %s", "Discount:", fmt(invoice.getDiscountAmount()), currency));
        lines.add(String.format("%-48s %10s %s", "Taxable Amount:", fmt(invoice.getTaxableAmount()), currency));
        if (invoice.getSupplyType() == SupplyType.INTER_STATE) {
            lines.add(String.format("%-48s %10s %s", "IGST:", fmt(invoice.getIgstAmount()), currency));
        } else {
            lines.add(String.format("%-48s %10s %s", "CGST:", fmt(invoice.getCgstAmount()), currency));
            lines.add(String.format("%-48s %10s %s", "SGST:", fmt(invoice.getSgstAmount()), currency));
        }
        lines.add(String.format("%-48s %10s %s", "Total Tax:", fmt(invoice.getTaxAmount()), currency));
        lines.add(String.format("%-48s %10s %s", "GRAND TOTAL:", fmt(invoice.getTotalAmount()), currency));
        lines.add(String.format("%-48s %10s %s", "Paid Amount:", fmt(invoice.getPaidAmount()), currency));
        lines.add(String.format("%-48s %10s %s", "Balance Due:", fmt(invoice.getBalanceDue()), currency));
        lines.add("==========================================================================");
        if (hasText(invoice.getCancellationReason())) {
            lines.add("Cancellation Reason: " + truncate(invoice.getCancellationReason(), 64));
        }
        return lines;
    }

    private byte[] assembleMultiPagePdf(List<List<String>> pages) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<Integer> offsets = new ArrayList<>();

        writeAscii(out, "%PDF-1.4\n");

        int pageCount = pages.size();
        int fontObjId = 3;
        int firstPageObjId = 4;

        offsets.add(out.size());
        writeAscii(out, "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");

        StringBuilder kids = new StringBuilder("[");
        for (int p = 0; p < pageCount; p++) {
            kids.append(firstPageObjId + (p * 2)).append(" 0 R ");
        }
        kids.append("]");
        offsets.add(out.size());
        writeAscii(out, "2 0 obj\n<< /Type /Pages /Kids " + kids + " /Count " + pageCount + " >>\nendobj\n");

        offsets.add(out.size());
        writeAscii(out, fontObjId + " 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Courier >>\nendobj\n");

        for (int p = 0; p < pageCount; p++) {
            int pageObjId = firstPageObjId + (p * 2);
            int contentObjId = pageObjId + 1;

            offsets.add(out.size());
            writeAscii(out, pageObjId + " 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] "
                    + "/Resources << /Font << /F1 " + fontObjId + " 0 R >> >> /Contents "
                    + contentObjId + " 0 R >>\nendobj\n");

            byte[] streamBytes = buildPageStream(pages.get(p), p + 1, pageCount);
            offsets.add(out.size());
            writeAscii(out, contentObjId + " 0 obj\n<< /Length " + streamBytes.length + " >>\nstream\n");
            out.writeBytes(streamBytes);
            writeAscii(out, "\nendstream\nendobj\n");
        }

        int totalObjects = offsets.size() + 1;
        int xrefStart = out.size();
        writeAscii(out, "xref\n0 " + totalObjects + "\n");
        writeAscii(out, "0000000000 65535 f \n");
        for (int offset : offsets) {
            writeAscii(out, String.format("%010d 00000 n \n", offset));
        }

        writeAscii(out, "trailer\n<< /Size " + totalObjects + " /Root 1 0 R >>\nstartxref\n" + xrefStart + "\n%%EOF\n");
        return out.toByteArray();
    }

    private byte[] buildPageStream(List<String> lines, int pageNum, int totalPages) {
        StringBuilder contentStream = new StringBuilder();
        contentStream.append("BT\n/F1 10 Tf\n");
        int y = 760;
        for (String line : lines) {
            contentStream.append("1 0 0 1 42 ").append(y).append(" Tm\n");
            contentStream.append("(").append(escapePdfText(line)).append(") Tj\n");
            y -= 14;
        }
        if (totalPages > 1) {
            contentStream.append("1 0 0 1 42 28 Tm\n");
            contentStream.append("(Page ").append(pageNum).append(" of ").append(totalPages).append(") Tj\n");
        }
        contentStream.append("ET\n");
        return contentStream.toString().getBytes(StandardCharsets.ISO_8859_1);
    }

    private void writeAscii(ByteArrayOutputStream out, String text) {
        out.writeBytes(text.getBytes(StandardCharsets.ISO_8859_1));
    }

    private String escapePdfText(String text) {
        String sanitized = text.replace("\r", " ").replace("\n", " ");
        return sanitized
                .replace("\\", "\\\\")
                .replace("(", "\\(")
                .replace(")", "\\)");
    }

    private String fmt(BigDecimal value) {
        return value != null ? value.toPlainString() : "0.00";
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private String safe(String value, String fallback) {
        return hasText(value) ? value.trim() : fallback;
    }

    private String truncate(String value, int maxLen) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        return trimmed.length() <= maxLen ? trimmed : trimmed.substring(0, maxLen - 3) + "...";
    }
}
