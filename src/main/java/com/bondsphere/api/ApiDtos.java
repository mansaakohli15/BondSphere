package com.bondsphere.api;

import com.bondsphere.domain.TermSheet;
import java.math.BigDecimal;
import java.util.List;

/** JSON request and response DTOs for the BondSphere REST API. */
public final class ApiDtos {

    private ApiDtos() {
    }

    public record BondPriceRequest(
            String bondId,
            String faceValue,
            String redemptionValue,
            String couponRate,
            String issueDate,
            String maturityDate,
            String couponFrequency,
            String dayCount,
            String businessDayConvention,
            String settlementDate,
            String annualYield,
            String compoundingFrequency,
            String yieldConvention,
            String notional,
            List<BigDecimal> shockBps) {

        public TermSheet toTermSheet() {
            return new TermSheet(bondId, faceValue, redemptionValue, couponRate,
                    issueDate, maturityDate, couponFrequency, dayCount, businessDayConvention);
        }
    }

    public record SolveYieldRequest(
            String bondId,
            String faceValue,
            String redemptionValue,
            String couponRate,
            String issueDate,
            String maturityDate,
            String couponFrequency,
            String dayCount,
            String businessDayConvention,
            String settlementDate,
            String targetCleanPer100,
            String compoundingFrequency,
            String yieldConvention) {

        public TermSheet toTermSheet() {
            return new TermSheet(bondId, faceValue, redemptionValue, couponRate,
                    issueDate, maturityDate, couponFrequency, dayCount, businessDayConvention);
        }
    }

    public record CurvePriceRequest(
            String bondId,
            String faceValue,
            String redemptionValue,
            String couponRate,
            String issueDate,
            String maturityDate,
            String couponFrequency,
            String dayCount,
            String businessDayConvention,
            String settlementDate,
            String spreadBps,
            String targetCleanPer100,
            String notional,
            String parallelShockBps,
            String twistShortBps,
            String twistLongBps) {

        public TermSheet toTermSheet() {
            return new TermSheet(bondId, faceValue, redemptionValue, couponRate,
                    issueDate, maturityDate, couponFrequency, dayCount, businessDayConvention);
        }
    }

    public record BatchPriceRequest(
            Integer syntheticCount,
            Integer threads,
            Boolean verifyInvariants,
            Boolean recordAudit) {
    }

    public record DemandCompareRequest(
            String instrumentId,
            double baselinePrice,
            double scenarioPrice) {
    }

    public record FlowRow(
            String accrualStart,
            String accrualEnd,
            String paymentDate,
            String yearFraction,
            BigDecimal couponAmount,
            BigDecimal principalAmount,
            BigDecimal totalAmount,
            BigDecimal discountFactor,
            BigDecimal presentValue,
            BigDecimal presentValuePer100) {
    }

    public record ShockRow(
            BigDecimal basisPoints,
            BigDecimal shockedCleanPer100,
            BigDecimal shockedDirtyPer100,
            BigDecimal actualChangePer100,
            BigDecimal durationEstimate,
            BigDecimal durationConvexityEstimate) {
    }

    public record BondPriceResponse(
            String bondId,
            String settlementDate,
            String calendarId,
            BigDecimal cleanPer100,
            BigDecimal accruedPer100,
            BigDecimal dirtyPer100,
            BigDecimal cleanAmount,
            BigDecimal accruedAmount,
            BigDecimal dirtyAmount,
            BigDecimal macaulayDuration,
            BigDecimal modifiedDuration,
            BigDecimal convexity,
            BigDecimal dv01Per100,
            BigDecimal dv01Amount,
            boolean invariantPassed,
            int invariantChecks,
            String auditId,
            String inputHash,
            String outputHash,
            List<FlowRow> cashFlows,
            List<ShockRow> shockLadder) {
    }

    public record SolveYieldResponse(
            String bondId,
            BigDecimal targetCleanPer100,
            BigDecimal solvedYield,
            int iterations,
            int bisectionSteps,
            BigDecimal repricedCleanPer100,
            BigDecimal dirtyPer100,
            BigDecimal accruedPer100,
            BigDecimal modifiedDuration,
            BigDecimal convexity,
            BigDecimal dv01Per100) {
    }

    public record KeyRateRow(
            String tenor,
            String date,
            BigDecimal zeroRatePct,
            BigDecimal effectiveDuration,
            BigDecimal dv01Per100) {
    }

    public record ReplayResultResponse(
            String auditId,
            String bondId,
            boolean verified,
            boolean inputHashMatches,
            boolean outputHashMatches,
            boolean invariantsPassed,
            BigDecimal storedCleanPer100,
            BigDecimal replayedCleanPer100,
            BigDecimal replayedDirtyPer100,
            String inputHash,
            String outputHash) {
    }

    public record CurvePriceResponse(
            String bondId,
            String snapshotId,
            String curveId,
            String dataOrigin,
            BigDecimal spreadBps,
            BigDecimal solvedZSpreadBps,
            BigDecimal cleanPer100,
            BigDecimal accruedPer100,
            BigDecimal dirtyPer100,
            BigDecimal effectiveDuration,
            BigDecimal effectiveConvexity,
            BigDecimal curveDv01Per100,
            BigDecimal keyRateDurationSum,
            List<KeyRateRow> keyRates,
            BigDecimal parallelShockChangePer100,
            BigDecimal twistShockChangePer100,
            Double demandQuantityChangePct,
            String demandInstrumentId,
            boolean invariantPassed) {
    }

    public record BatchItemSummary(
            int index,
            String taskId,
            String bondId,
            boolean succeeded,
            BigDecimal cleanPer100,
            BigDecimal dirtyPer100,
            BigDecimal modifiedDuration,
            BigDecimal dv01Per100,
            String auditId,
            String error) {
    }

    public record BatchPriceResponse(
            int totalCount,
            int succeededCount,
            int failedCount,
            int threadCount,
            double elapsedMs,
            double throughputBondsPerSec,
            BigDecimal totalDirtyNotional,
            BigDecimal totalDv01Amount,
            List<BatchItemSummary> items) {
    }
}
