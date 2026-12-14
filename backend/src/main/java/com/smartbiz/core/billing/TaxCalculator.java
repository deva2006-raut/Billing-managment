package com.smartbiz.core.billing;

import com.smartbiz.core.common.BadRequestException;
import com.smartbiz.core.domain.model.Product;
import com.smartbiz.core.domain.model.SupplyType;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Component
public class TaxCalculator {

    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    public record LineInput(
            Product product,
            int quantity,
            BigDecimal lineDiscountAmount
    ) {
    }

    public record CalculatedLine(
            Product product,
            int quantity,
            BigDecimal unitPrice,
            boolean taxInclusive,
            BigDecimal taxRatePercent,
            BigDecimal discountAmount,
            BigDecimal taxableAmount,
            BigDecimal cgstAmount,
            BigDecimal sgstAmount,
            BigDecimal igstAmount,
            BigDecimal taxAmount,
            BigDecimal lineTotal
    ) {
    }

    public record CalculatedInvoice(
            SupplyType supplyType,
            BigDecimal subtotal,
            BigDecimal discountAmount,
            BigDecimal taxableAmount,
            BigDecimal cgstAmount,
            BigDecimal sgstAmount,
            BigDecimal igstAmount,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            List<CalculatedLine> lines
    ) {
    }

    public SupplyType resolveSupplyType(String businessStateCode, String customerStateCode, String overrideStateCode) {
        String bState = normalize(businessStateCode);
        String cState = normalize(overrideStateCode) != null
                ? normalize(overrideStateCode)
                : normalize(customerStateCode);

        if (bState != null && cState != null && !bState.equalsIgnoreCase(cState)) {
            return SupplyType.INTER_STATE;
        }
        return SupplyType.INTRA_STATE;
    }

    public CalculatedInvoice calculate(
            List<LineInput> inputs,
            BigDecimal invoiceDiscountAmount,
            SupplyType supplyType
    ) {
        if (inputs == null || inputs.isEmpty()) {
            throw new BadRequestException("At least one line item is required.");
        }

        BigDecimal requestedInvoiceDiscount = scale(invoiceDiscountAmount);
        if (requestedInvoiceDiscount.compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException("Invoice discount cannot be negative.");
        }

        List<BigDecimal> grossAmounts = new ArrayList<>(inputs.size());
        List<BigDecimal> lineDiscounts = new ArrayList<>(inputs.size());
        List<BigDecimal> netAfterLineDiscount = new ArrayList<>(inputs.size());

        BigDecimal totalGross = BigDecimal.ZERO;
        BigDecimal totalNetAfterLineDiscount = BigDecimal.ZERO;

        for (LineInput input : inputs) {
            if (input.quantity() <= 0) {
                throw new BadRequestException("Item quantity must be at least 1.");
            }
            BigDecimal unitPrice = scale(input.product().getUnitPrice());
            BigDecimal gross = unitPrice.multiply(BigDecimal.valueOf(input.quantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineDiscount = scale(input.lineDiscountAmount());
            if (lineDiscount.compareTo(BigDecimal.ZERO) < 0) {
                throw new BadRequestException("Line discount cannot be negative.");
            }
            if (lineDiscount.compareTo(gross) > 0) {
                throw new BadRequestException(
                        "Discount cannot exceed line amount for product: " + input.product().getName());
            }
            BigDecimal net = gross.subtract(lineDiscount).setScale(2, RoundingMode.HALF_UP);
            grossAmounts.add(gross);
            lineDiscounts.add(lineDiscount);
            netAfterLineDiscount.add(net);
            totalGross = totalGross.add(gross);
            totalNetAfterLineDiscount = totalNetAfterLineDiscount.add(net);
        }

        if (requestedInvoiceDiscount.compareTo(totalNetAfterLineDiscount) > 0) {
            throw new BadRequestException("Invoice discount cannot exceed item subtotal after line discounts.");
        }

        List<BigDecimal> allocatedInvoiceDiscounts = allocateProportionalDiscount(
                netAfterLineDiscount, totalNetAfterLineDiscount, requestedInvoiceDiscount
        );

        List<CalculatedLine> calculatedLines = new ArrayList<>(inputs.size());
        BigDecimal sumDiscount = BigDecimal.ZERO;
        BigDecimal sumTaxable = BigDecimal.ZERO;
        BigDecimal sumCgst = BigDecimal.ZERO;
        BigDecimal sumSgst = BigDecimal.ZERO;
        BigDecimal sumIgst = BigDecimal.ZERO;
        BigDecimal sumTax = BigDecimal.ZERO;
        BigDecimal sumTotal = BigDecimal.ZERO;

        for (int i = 0; i < inputs.size(); i++) {
            LineInput input = inputs.get(i);
            Product product = input.product();
            BigDecimal unitPrice = scale(product.getUnitPrice());
            BigDecimal totalLineDiscount = lineDiscounts.get(i).add(allocatedInvoiceDiscounts.get(i))
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal discountedAmount = grossAmounts.get(i).subtract(totalLineDiscount)
                    .setScale(2, RoundingMode.HALF_UP);

            BigDecimal taxRate = scale(product.getTaxRatePercent());
            boolean taxInclusive = product.isTaxInclusive();

            BigDecimal taxable;
            BigDecimal tax;
            BigDecimal lineTotal;

            if (taxRate.compareTo(BigDecimal.ZERO) > 0) {
                if (taxInclusive) {
                    BigDecimal divisor = BigDecimal.ONE.add(
                            taxRate.divide(ONE_HUNDRED, 6, RoundingMode.HALF_UP)
                    );
                    taxable = discountedAmount.divide(divisor, 2, RoundingMode.HALF_UP);
                    tax = discountedAmount.subtract(taxable).setScale(2, RoundingMode.HALF_UP);
                    lineTotal = discountedAmount;
                } else {
                    taxable = discountedAmount;
                    tax = taxable.multiply(taxRate).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
                    lineTotal = taxable.add(tax).setScale(2, RoundingMode.HALF_UP);
                }
            } else {
                taxable = discountedAmount;
                tax = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                lineTotal = discountedAmount;
            }

            BigDecimal cgst = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            BigDecimal sgst = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            BigDecimal igst = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

            if (tax.compareTo(BigDecimal.ZERO) > 0) {
                if (supplyType == SupplyType.INTER_STATE) {
                    igst = tax;
                } else {
                    cgst = tax.divide(TWO, 2, RoundingMode.HALF_UP);
                    sgst = tax.subtract(cgst).setScale(2, RoundingMode.HALF_UP);
                }
            }

            calculatedLines.add(new CalculatedLine(
                    product,
                    input.quantity(),
                    unitPrice,
                    taxInclusive,
                    taxRate,
                    totalLineDiscount,
                    taxable,
                    cgst,
                    sgst,
                    igst,
                    tax,
                    lineTotal
            ));

            sumDiscount = sumDiscount.add(totalLineDiscount);
            sumTaxable = sumTaxable.add(taxable);
            sumCgst = sumCgst.add(cgst);
            sumSgst = sumSgst.add(sgst);
            sumIgst = sumIgst.add(igst);
            sumTax = sumTax.add(tax);
            sumTotal = sumTotal.add(lineTotal);
        }

        return new CalculatedInvoice(
                supplyType,
                totalGross.setScale(2, RoundingMode.HALF_UP),
                sumDiscount.setScale(2, RoundingMode.HALF_UP),
                sumTaxable.setScale(2, RoundingMode.HALF_UP),
                sumCgst.setScale(2, RoundingMode.HALF_UP),
                sumSgst.setScale(2, RoundingMode.HALF_UP),
                sumIgst.setScale(2, RoundingMode.HALF_UP),
                sumTax.setScale(2, RoundingMode.HALF_UP),
                sumTotal.setScale(2, RoundingMode.HALF_UP),
                calculatedLines
        );
    }

    private List<BigDecimal> allocateProportionalDiscount(
            List<BigDecimal> netAmounts,
            BigDecimal totalNet,
            BigDecimal invoiceDiscount
    ) {
        List<BigDecimal> allocations = new ArrayList<>(netAmounts.size());
        if (invoiceDiscount.compareTo(BigDecimal.ZERO) == 0 || totalNet.compareTo(BigDecimal.ZERO) == 0) {
            for (int i = 0; i < netAmounts.size(); i++) {
                allocations.add(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            }
            return allocations;
        }

        BigDecimal remaining = invoiceDiscount;
        for (int i = 0; i < netAmounts.size(); i++) {
            BigDecimal lineNet = netAmounts.get(i).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            BigDecimal share = invoiceDiscount
                    .multiply(lineNet)
                    .divide(totalNet, 2, RoundingMode.HALF_UP);
            if (share.compareTo(lineNet) > 0) {
                share = lineNet;
            }
            if (share.compareTo(remaining) > 0) {
                share = remaining;
            }
            allocations.add(share);
            remaining = remaining.subtract(share);
        }

        // Distribute any residual rounding cents strictly within each line's remaining net headroom.
        for (int i = netAmounts.size() - 1; i >= 0 && remaining.compareTo(BigDecimal.ZERO) > 0; i--) {
            BigDecimal lineNet = netAmounts.get(i).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            BigDecimal headroom = lineNet.subtract(allocations.get(i));
            if (headroom.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal extra = remaining.min(headroom);
                allocations.set(i, allocations.get(i).add(extra).setScale(2, RoundingMode.HALF_UP));
                remaining = remaining.subtract(extra);
            }
        }
        return allocations;
    }

    private BigDecimal scale(BigDecimal value) {
        return value != null
                ? value.setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    private String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
