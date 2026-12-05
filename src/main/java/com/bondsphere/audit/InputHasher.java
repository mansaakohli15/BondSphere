package com.bondsphere.audit;

import com.bondsphere.domain.BondTerms;
import com.bondsphere.marketdata.Spread;
import com.bondsphere.marketdata.ZeroCurve;
import com.bondsphere.pricing.BondValuation;
import com.bondsphere.pricing.CurveValuation;
import com.bondsphere.pricing.YieldInput;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Objects;

/** Canonical SHA-256 hashing of valuation inputs and outputs for deterministic audit replay. */
public final class InputHasher {

    private static final HexFormat HEX = HexFormat.of();

    private InputHasher() {
    }

    public static String sha256(String payload) {
        Objects.requireNonNull(payload, "payload");
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HEX.formatHex(digest.digest(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public static String canonicalYieldSpec(BondTerms terms, String calendarId,
            LocalDate settlementDate, YieldInput yieldInput, BigDecimal notional) {
        return String.join("|",
                "YIELD_VALUATION",
                terms.bondId(),
                terms.faceValue().stripTrailingZeros().toPlainString(),
                terms.redemptionValue().stripTrailingZeros().toPlainString(),
                terms.couponRate().stripTrailingZeros().toPlainString(),
                terms.issueDate().toString(),
                terms.maturityDate().toString(),
                terms.couponFrequency().name(),
                terms.dayCount().name(),
                terms.businessDayConvention().name(),
                calendarId,
                settlementDate.toString(),
                yieldInput.annualYield().stripTrailingZeros().toPlainString(),
                yieldInput.compounding().name(),
                yieldInput.convention().name(),
                notional.stripTrailingZeros().toPlainString());
    }

    public static String hashYieldInputs(BondTerms terms, String calendarId,
            LocalDate settlementDate, YieldInput yieldInput, BigDecimal notional) {
        return sha256(canonicalYieldSpec(
                terms, calendarId, settlementDate, yieldInput, notional));
    }

    public static String hashYieldOutput(BondValuation valuation) {
        String canonical = String.join("|",
                valuation.dirtyAmount().stripTrailingZeros().toPlainString(),
                valuation.accruedAmount().stripTrailingZeros().toPlainString(),
                valuation.cleanAmount().stripTrailingZeros().toPlainString(),
                valuation.pricePer100().dirtyPer100().toPlainString(),
                valuation.pricePer100().cleanPer100().toPlainString(),
                valuation.pricePer100().accruedPer100().toPlainString());
        return sha256(canonical);
    }

    public static String hashCurveInputs(BondTerms terms, String calendarId,
            LocalDate settlementDate, ZeroCurve curve, Spread spread, BigDecimal notional) {
        StringBuilder sb = new StringBuilder();
        sb.append("CURVE_VALUATION|").append(terms.bondId())
                .append('|').append(terms.faceValue().stripTrailingZeros().toPlainString())
                .append('|').append(terms.redemptionValue().stripTrailingZeros().toPlainString())
                .append('|').append(terms.couponRate().stripTrailingZeros().toPlainString())
                .append('|').append(terms.issueDate())
                .append('|').append(terms.maturityDate())
                .append('|').append(terms.couponFrequency().name())
                .append('|').append(terms.dayCount().name())
                .append('|').append(terms.businessDayConvention().name())
                .append('|').append(calendarId)
                .append('|').append(settlementDate)
                .append('|').append(curve.asOf())
                .append('|').append(curve.timeBasis().name())
                .append('|').append(curve.compounding().name())
                .append('|').append(curve.extrapolation().name())
                .append('|').append(spread.rate().stripTrailingZeros().toPlainString())
                .append('|').append(notional.stripTrailingZeros().toPlainString());
        curve.points().forEach(p -> sb.append('|').append(p.date())
                .append(':').append(p.zeroRate().stripTrailingZeros().toPlainString()));
        return sha256(sb.toString());
    }

    public static String hashCurveOutput(CurveValuation valuation) {
        String canonical = String.join("|",
                valuation.dirtyAmount().stripTrailingZeros().toPlainString(),
                valuation.accruedAmount().stripTrailingZeros().toPlainString(),
                valuation.cleanAmount().stripTrailingZeros().toPlainString(),
                valuation.pricePer100().dirtyPer100().toPlainString(),
                valuation.pricePer100().cleanPer100().toPlainString());
        return sha256(canonical);
    }
}
