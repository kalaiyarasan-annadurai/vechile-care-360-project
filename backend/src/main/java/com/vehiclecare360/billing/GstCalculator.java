package com.vehiclecare360.billing;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class GstCalculator {
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal TWO = new BigDecimal("2");

    private GstCalculator() {}

    public static LineTaxResult computeLine(
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal discountAmount,
            BigDecimal taxRate,
            boolean nonGst,
            boolean interState
    ) {
        BigDecimal qty = quantity != null ? quantity : BigDecimal.ONE;
        BigDecimal price = unitPrice != null ? unitPrice : BigDecimal.ZERO;
        BigDecimal disc = discountAmount != null ? discountAmount.max(BigDecimal.ZERO) : BigDecimal.ZERO;

        BigDecimal gross = qty.multiply(price).setScale(2, RoundingMode.HALF_UP);
        BigDecimal taxable = gross.subtract(disc).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

        if (nonGst || taxRate == null || taxRate.compareTo(BigDecimal.ZERO) <= 0) {
            return new LineTaxResult(gross, disc, taxable, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, taxable);
        }

        BigDecimal totalTax = taxable.multiply(taxRate).divide(HUNDRED, 2, RoundingMode.HALF_UP);
        BigDecimal cgst = BigDecimal.ZERO;
        BigDecimal sgst = BigDecimal.ZERO;
        BigDecimal igst = BigDecimal.ZERO;

        if (interState) {
            igst = totalTax;
        } else {
            cgst = totalTax.divide(TWO, 2, RoundingMode.HALF_UP);
            sgst = totalTax.subtract(cgst).setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal lineTotal = taxable.add(cgst).add(sgst).add(igst).setScale(2, RoundingMode.HALF_UP);
        return new LineTaxResult(gross, disc, taxable, taxRate, cgst, sgst, igst, lineTotal);
    }

    public record LineTaxResult(
            BigDecimal gross,
            BigDecimal discount,
            BigDecimal taxable,
            BigDecimal effectiveRate,
            BigDecimal cgst,
            BigDecimal sgst,
            BigDecimal igst,
            BigDecimal lineTotal
    ) {}
}
