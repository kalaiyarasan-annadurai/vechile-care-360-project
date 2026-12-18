package com.vehiclecare360.billing;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.assertThat;

class GstCalculatorTest {

    @Test
    void intraStateSplitsTaxEquallyIntoCgstAndSgst() {
        var res = GstCalculator.computeLine(
                new BigDecimal("2"),
                new BigDecimal("500.00"),
                new BigDecimal("100.00"),
                new BigDecimal("18.00"),
                false,
                false
        );
        assertThat(res.gross()).isEqualByComparingTo("1000.00");
        assertThat(res.taxable()).isEqualByComparingTo("900.00");
        assertThat(res.cgst()).isEqualByComparingTo("81.00");
        assertThat(res.sgst()).isEqualByComparingTo("81.00");
        assertThat(res.igst()).isEqualByComparingTo("0.00");
        assertThat(res.lineTotal()).isEqualByComparingTo("1062.00");
    }

    @Test
    void interStateAppliesIgstOnly() {
        var res = GstCalculator.computeLine(
                new BigDecimal("1"),
                new BigDecimal("1000.00"),
                BigDecimal.ZERO,
                new BigDecimal("28.00"),
                false,
                true
        );
        assertThat(res.cgst()).isEqualByComparingTo("0.00");
        assertThat(res.sgst()).isEqualByComparingTo("0.00");
        assertThat(res.igst()).isEqualByComparingTo("280.00");
        assertThat(res.lineTotal()).isEqualByComparingTo("1280.00");
    }

    @Test
    void nonGstZeroesAllTax() {
        var res = GstCalculator.computeLine(
                new BigDecimal("1"),
                new BigDecimal("650.00"),
                BigDecimal.ZERO,
                new BigDecimal("18.00"),
                true,
                false
        );
        assertThat(res.cgst()).isEqualByComparingTo("0.00");
        assertThat(res.sgst()).isEqualByComparingTo("0.00");
        assertThat(res.igst()).isEqualByComparingTo("0.00");
        assertThat(res.lineTotal()).isEqualByComparingTo("650.00");
    }
}
