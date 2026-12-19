package com.smartbiz.core.billing;

import com.smartbiz.core.common.UnicodePdfRenderer;
import com.smartbiz.core.common.UnicodePdfRenderer.Align;
import com.smartbiz.core.common.UnicodePdfRenderer.Line;
import com.smartbiz.core.domain.model.Invoice;
import com.smartbiz.core.domain.model.InvoiceItem;
import com.smartbiz.core.domain.model.SupplyType;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * PDF 1.4 generator producing printable tax invoices with embedded Unicode typography
 * directly from persisted invoice snapshots.
 */
@Component
public class InvoicePdfGenerator {

    private static final int LINES_PER_PAGE = 48;
    private static final float LEFT_MARGIN = 42f;
    private static final float ITEM_X = 42f;
    private static final float ITEM_WIDTH = 220f;
    private static final float QTY_RIGHT_X = 300f;
    private static final float PRICE_RIGHT_X = 380f;
    private static final float GST_RIGHT_X = 440f;
    private static final float TAX_RIGHT_X = 510f;
    private static final float TOTAL_RIGHT_X = 588f;
    private static final float LABEL_WIDTH = 380f;
    private static final float AMOUNT_RIGHT_X = 540f;
    private static final float AMOUNT_WIDTH = 120f;
    private static final float CURRENCY_X = 550f;
    private static final float CURRENCY_WIDTH = 38f;
    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'").withZone(ZoneOffset.UTC);

    public byte[] render(Invoice invoice, List<InvoiceItem> items) {
        List<Line> headerLines = buildHeaderLines(invoice);
        List<Line> tableHeaderLines = buildTableHeaderLines();
        List<Line> itemLines = new ArrayList<>();
        for (InvoiceItem item : items) {
            itemLines.add(buildItemLine(item));
        }
        List<Line> footerLines = buildFooterLines(invoice);
        List<List<Line>> pages = paginate(headerLines, tableHeaderLines, itemLines, footerLines);
        return UnicodePdfRenderer.render(pages, 10f, LEFT_MARGIN, 14f, 760f, pages.size() > 1);
    }

    private List<Line> buildHeaderLines(Invoice invoice) {
        List<Line> lines = new ArrayList<>();
        lines.add(UnicodePdfRenderer.rule());
        lines.add(UnicodePdfRenderer.text("SMARTBIZ TAX INVOICE"));
        lines.add(UnicodePdfRenderer.rule());
        lines.add(UnicodePdfRenderer.text("Business: " + safe(invoice.getBusinessNameSnapshot(), "SmartBiz Merchant")));
        if (hasText(invoice.getBusinessGstinSnapshot())) {
            lines.add(UnicodePdfRenderer.text("Business GSTIN: " + invoice.getBusinessGstinSnapshot()
                    + (hasText(invoice.getBusinessStateSnapshot())
                    ? " | State: " + invoice.getBusinessStateSnapshot()
                    : "")));
        }
        if (hasText(invoice.getBusinessAddressSnapshot())) {
            lines.add(UnicodePdfRenderer.text("Address: " + truncate(invoice.getBusinessAddressSnapshot(), 74)));
        }
        lines.add(UnicodePdfRenderer.rule());
        lines.add(UnicodePdfRenderer.text("Invoice No: " + invoice.getInvoiceNumber()
                + "   | Status: " + invoice.getStatus()));
        lines.add(UnicodePdfRenderer.text("Issued At : " + DATE_FMT.format(invoice.getIssuedAt())
                + " | Supply: " + invoice.getSupplyType()));
        lines.add(UnicodePdfRenderer.text("Customer  : " + safe(invoice.getCustomerNameSnapshot(), "Walk-in Customer")));
        if (hasText(invoice.getCustomerGstinSnapshot())) {
            lines.add(UnicodePdfRenderer.text("Cust GSTIN: " + invoice.getCustomerGstinSnapshot()
                    + (hasText(invoice.getCustomerStateSnapshot())
                    ? " | State: " + invoice.getCustomerStateSnapshot()
                    : "")));
        }
        if (hasText(invoice.getCustomerPhoneSnapshot()) || hasText(invoice.getCustomerEmailSnapshot())) {
            lines.add(UnicodePdfRenderer.text("Contact   : " + safe(invoice.getCustomerPhoneSnapshot(), "-")
                    + " | " + safe(invoice.getCustomerEmailSnapshot(), "-")));
        }
        lines.add(UnicodePdfRenderer.rule());
        return lines;
    }

    private List<Line> buildTableHeaderLines() {
        List<Line> lines = new ArrayList<>();
        lines.add(UnicodePdfRenderer.columns(
                UnicodePdfRenderer.cell("ITEM", ITEM_X, ITEM_WIDTH, Align.LEFT),
                UnicodePdfRenderer.cell("QTY", QTY_RIGHT_X, 60f, Align.RIGHT),
                UnicodePdfRenderer.cell("PRICE", PRICE_RIGHT_X, 80f, Align.RIGHT),
                UnicodePdfRenderer.cell("GST%", GST_RIGHT_X, 60f, Align.RIGHT),
                UnicodePdfRenderer.cell("TAX", TAX_RIGHT_X, 70f, Align.RIGHT),
                UnicodePdfRenderer.cell("TOTAL", TOTAL_RIGHT_X, 78f, Align.RIGHT)
        ));
        lines.add(UnicodePdfRenderer.rule());
        return lines;
    }

    private Line buildItemLine(InvoiceItem item) {
        String title = truncate(item.getProductNameSnapshot(), 26);
        return UnicodePdfRenderer.columns(
                UnicodePdfRenderer.cell(title, ITEM_X, ITEM_WIDTH, Align.LEFT),
                UnicodePdfRenderer.cell(String.valueOf(item.getQuantity()), QTY_RIGHT_X, 60f, Align.RIGHT),
                UnicodePdfRenderer.cell(fmt(item.getUnitPriceSnapshot()), PRICE_RIGHT_X, 80f, Align.RIGHT),
                UnicodePdfRenderer.cell(fmt(item.getTaxRatePercent()) + "%", GST_RIGHT_X, 60f, Align.RIGHT),
                UnicodePdfRenderer.cell(fmt(item.getTaxAmount()), TAX_RIGHT_X, 70f, Align.RIGHT),
                UnicodePdfRenderer.cell(fmt(item.getLineTotal()), TOTAL_RIGHT_X, 78f, Align.RIGHT)
        );
    }

    private List<Line> buildFooterLines(Invoice invoice) {
        List<Line> lines = new ArrayList<>();
        String currency = currencyLabel(invoice.getCurrencyCode());
        lines.add(UnicodePdfRenderer.rule());
        lines.add(totalLine("Subtotal (Gross):", fmt(invoice.getSubtotal()), currency));
        lines.add(totalLine("Discount:", fmt(invoice.getDiscountAmount()), currency));
        lines.add(totalLine("Taxable Amount:", fmt(invoice.getTaxableAmount()), currency));
        if (invoice.getSupplyType() == SupplyType.INTER_STATE) {
            lines.add(totalLine("IGST:", fmt(invoice.getIgstAmount()), currency));
        } else {
            lines.add(totalLine("CGST:", fmt(invoice.getCgstAmount()), currency));
            lines.add(totalLine("SGST:", fmt(invoice.getSgstAmount()), currency));
        }
        lines.add(totalLine("Total Tax:", fmt(invoice.getTaxAmount()), currency));
        lines.add(totalLine("GRAND TOTAL:", fmt(invoice.getTotalAmount()), currency));
        lines.add(totalLine("Paid Amount:", fmt(invoice.getPaidAmount()), currency));
        lines.add(totalLine("Balance Due:", fmt(invoice.getBalanceDue()), currency));
        lines.add(UnicodePdfRenderer.rule());
        if (hasText(invoice.getCancellationReason())) {
            lines.add(UnicodePdfRenderer.text("Cancellation Reason: " + truncate(invoice.getCancellationReason(), 64)));
        }
        return lines;
    }

    private Line totalLine(String label, String amount, String currency) {
        return UnicodePdfRenderer.columns(
                UnicodePdfRenderer.cell(label, LEFT_MARGIN, LABEL_WIDTH, Align.LEFT),
                UnicodePdfRenderer.cell(amount, AMOUNT_RIGHT_X, AMOUNT_WIDTH, Align.RIGHT),
                UnicodePdfRenderer.cell(currency, CURRENCY_X, CURRENCY_WIDTH, Align.LEFT)
        );
    }

    private List<List<Line>> paginate(
            List<Line> headerLines,
            List<Line> tableHeaderLines,
            List<Line> itemLines,
            List<Line> footerLines
    ) {
        List<List<Line>> pages = new ArrayList<>();
        List<Line> current = new ArrayList<>(headerLines);
        current.addAll(tableHeaderLines);
        for (Line itemLine : itemLines) {
            if (current.size() >= LINES_PER_PAGE) {
                pages.add(current);
                current = new ArrayList<>(tableHeaderLines);
            }
            current.add(itemLine);
        }
        for (Line footerLine : footerLines) {
            if (current.size() >= LINES_PER_PAGE) {
                pages.add(current);
                current = new ArrayList<>(tableHeaderLines);
            }
            current.add(footerLine);
        }
        pages.add(current);
        return pages;
    }

    private String currencyLabel(String currencyCode) {
        if (!hasText(currencyCode)) {
            return "USD";
        }
        String trimmed = currencyCode.trim();
        return "INR".equalsIgnoreCase(trimmed) ? "₹" : trimmed;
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
