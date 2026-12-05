package com.bondsphere.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class TermSheetParserTest {

    private static final String[] VALID = {"TEST-1", "1000", "1000", "0.085", "2025-01-01",
            "2030-01-01", "SEMIANNUAL", "ACT_ACT_ICMA", "MODIFIED_FOLLOWING"};

    private static TermSheet sheet(String[] f) {
        return new TermSheet(f[0], f[1], f[2], f[3], f[4], f[5], f[6], f[7], f[8]);
    }

    private static List<String> problems(String[] fields) {
        InvalidTermSheetException e = assertThrows(InvalidTermSheetException.class,
                () -> TermSheetParser.parse(sheet(fields)));
        return e.errors().stream().map(x -> x.field() + ":" + x.code()).toList();
    }

    private static void expectOnly(int index, String value, String expected) {
        String[] fields = VALID.clone();
        fields[index] = value;
        assertEquals(List.of(expected), problems(fields));
    }

    @Test
    void parsesValidSheet() {
        assertEquals(CouponFrequency.SEMIANNUAL,
                TermSheetParser.parse(sheet(VALID)).couponFrequency());
    }

    @Test
    void reportsBadIdentifier() {
        expectOnly(0, " ", "bondId:MISSING");
        expectOnly(0, "has space", "bondId:MALFORMED");
    }

    @Test
    void reportsBadAmounts() {
        expectOnly(1, "0", "faceValue:NOT_POSITIVE");
        expectOnly(2, "-5", "redemptionValue:NOT_POSITIVE");
        expectOnly(1, "abc", "faceValue:MALFORMED");
        expectOnly(1, "1000000000000001", "faceValue:OUT_OF_RANGE");
        expectOnly(1, "1E+999999999", "faceValue:OUT_OF_RANGE");
        expectOnly(2, "1E-999999999", "redemptionValue:TOO_PRECISE");
    }

    @Test
    void reportsBadCouponRates() {
        expectOnly(3, "-0.01", "couponRate:OUT_OF_RANGE");
        expectOnly(3, "8.5", "couponRate:OUT_OF_RANGE");
        expectOnly(3, "0.00000000001", "couponRate:TOO_PRECISE");
        expectOnly(3, null, "couponRate:MISSING");
    }

    @Test
    void reportsBadDates() {
        expectOnly(4, "2025-02-30", "issueDate:MALFORMED");
        expectOnly(4, "01-01-2025", "issueDate:MALFORMED");
        expectOnly(5, "2025-01-01", "maturityDate:DATE_ORDER");
        expectOnly(5, "2201-01-01", "maturityDate:OUT_OF_RANGE");
    }

    @Test
    void reportsUnsupportedChoices() {
        expectOnly(6, "WEEKLY", "couponFrequency:UNSUPPORTED");
        expectOnly(7, "ACTUAL_ACTUAL", "dayCount:UNSUPPORTED");
        expectOnly(8, "NEAREST", "businessDayConvention:UNSUPPORTED");
    }

    @Test
    void reportsInconsistentCouponAndFrequency() {
        expectOnly(6, "ZERO", "couponRate:INCONSISTENT");
        expectOnly(3, "0", "couponFrequency:INCONSISTENT");
    }

    @Test
    void reportsAllProblemsTogether() {
        String[] fields = {null, "-1", "x", "2", "2030-01-01", "2025-01-01",
                "WEEKLY", null, "NEAREST"};
        assertEquals(List.of(
                "redemptionValue:MALFORMED",
                "couponFrequency:UNSUPPORTED",
                "businessDayConvention:UNSUPPORTED",
                "bondId:MISSING",
                "faceValue:NOT_POSITIVE",
                "couponRate:OUT_OF_RANGE",
                "maturityDate:DATE_ORDER",
                "dayCount:MISSING"), problems(fields));
    }

    @Test
    void emptySheetReportsEveryField() {
        assertEquals(9, problems(new String[9]).size());
    }
}
