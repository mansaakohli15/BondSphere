# Technical Submission Report

- **Submission Header:** Problem 1 – High-Precision Bond Pricing Engine
- **Candidate Name:** Mansaa Kohli
- **Institution & Roll Identifier:** VIT Bhopal University | 23BAI10276
- **GitHub Repository Link:** https://github.com/mansaakohli15/BondSphere
- **Target Commit Hash:** `[PENDING_FINAL_COMMIT_SHA]`

## 1. Problem Definition
Construct a deterministic, high-throughput fixed-income pricing and analytics engine handling term-sheet validation, holiday-adjusted cash-flow schedules, day-count fractions, yield and Z-spread solving, duration/convexity/key-rate risk, and price elasticity of demand—while guaranteeing strict financial invariants under concurrent execution.

## 2. Solution Approach & Use Case
BondSphere provides a dual-mode Java 21 workflow:
1. **Input & Validation:** Term sheets, calendars, and zero curves are submitted via CLI, REST API, or Web Workbench; all validation errors aggregate in one pass.
2. **Valuation & Risk:** Computes clean/dirty/accrued prices, Macaulay/modified duration, convexity, DV01, yield ladders, Z-spread, and vertex key-rate durations (KRD).
3. **Demand & Batch:** Reprices portfolios on a bounded thread pool, models demand shifts via log-log OLS elasticity, enforces invariants, and persists SHA-256 hashes to H2 for replay.

**Trade-Off:** Pricing/risk run in `BigDecimal` (`DECIMAL128`, 50-digit internals) rather than IEEE-754 `double` to prevent binary rounding drift, isolating `double` to OLS statistics (`demand`).

## 3. User Interface Design
In `serve` mode, Spring Boot hosts an analytics workbench (`src/main/resources/static/`) with four panels:
- **Bond Pricer & Solver:** Term-sheet editor, conventions, KPIs, cash-flow table, and SVG price-yield shock chart.
- **Zero Curve & KRD:** Zero-curve plot, Z-spread solver, parallel/twist shocks, and vertex KRD bar chart.
- **Demand Elasticity:** `ln(Q)` vs `ln(P)` OLS scatter/fit plot, diagnostics, and quantity simulator.
- **Batch & Audit Ledger:** Bounded-pool portfolio runner and H2 SHA-256 audit table.

## 4. System Architecture & Technical Approach
- **Rationals & Decimal Math:** Six day-count conventions (`ACT/ACT ICMA`, `ACT/365F`, `ACT/360`, `30/360 US Bond`, `30/360 US SIFMA`, `30E/360`) return reduced `YearFraction` values; division occurs at use. `DecimalMath` computes fractional powers via 50-digit `sqrt`-reduced `ln` and Taylor `exp` (`1e-55` cutoff), using recurrence (`df_i = df_{i-1} * step`) across regular coupon schedules.
- **Solvers:** `YieldSolver` and `SpreadSolver` use bracketed Newton-Raphson with analytic derivatives and bisection fallback across `[-0.99, 10]`.
- **Curve & Risk:** `ZeroCurve` uses $O(\log n)$ binary search with linear interpolation; `KeyRateRisk` applies +/-1 bp vertex tent shocks.
- **Demand OLS:** `LogLogRegression` computes centered OLS fits, Lanczos/incomplete-beta Student-$t$ CIs, leverage, Cook's distance, studentized residuals, and Durbin-Watson.

## 5. Invariants, Concurrency & Edge Conditions
- **Invariants:** `ValuationInvariantVerifier` checks `dirty = clean + accrued`, `dirty = sum(PV)`, `0 <= accrued <= coupon`, positive discount factors, price-yield monotonicity, KRD sum additivity (`|sum(KRD) - EffDur| < 1e-3`), and replay determinism. ArchUnit (`ArchitectureTest`) forbids Spring/SQL imports in core packages.
- **Concurrency:** `BatchPricingEngine` uses a bounded `FixedThreadPool`, preserves submission order, and isolates item-level failures.
- **Edge & Adversarial Tests:** 238 JUnit 5 tests cover QuantLib 1.44 parity (`1E-9`), NumPy/SciPy OLS parity, randomized multi-convention fuzzing, leap-day/month-end/negative-yield boundaries, `30E/360` zero-exponent indeterminacy, and tampered cash-flow rejection.

## 6. Empirical Benchmarks & Performance Metrics
Measured on **JDK 21.0.4 (OpenJDK 64-Bit Server VM), Windows 11 amd64, 16 CPUs, 3944 MB max heap** across 2,000 synthetic multi-convention bonds (`benchmark --count 2000`):
- **Single-Thread Pricing:** `2,159.0 bonds/sec` (`p50 = 193.7 µs`, `p95 = 501.1 µs`, `p99 = 851.2 µs`)
- **Bounded 16-Thread Batch:** `12,788.7 bonds/sec` (**`5.92x` speedup**)
- **Yield Solver (`1E-12` tol):** `527.1 solves/sec` (`p50 = 1,414.2 µs`, `p95 = 3,144.3 µs`, `p99 = 4,933.7 µs`)
- **Eval Batch (1,000 bonds + schedule + risk + invariants + SHA-256 audit):** `596.53 ms` (`1,676.4 bonds/sec`, 0 failures)

## 7. Trade-Off Analysis & Scalability Limits
- **Trade-Offs:** `DECIMAL128` sacrifices ~10–20× CPU throughput versus `double` for accounting-exact determinism; immutable `ZeroCurve` and `BondTerms` enable lock-free parallelism.
- **10× Bottlenecks & Remediation:** At 10× volume (~100k bonds): (1) repeated `ScheduleGenerator` / `HolidayCalendar` work can be cached by `(termsHash, calendarId)`; (2) synchronous H2 `MERGE` writes in `JdbcAuditStore` become I/O-bound and should shift to JDBC batching or an async ring-buffer writer.

## 8. AI Assistance Audit Log (Mandatory)
- **Tools Used:** Claude (initial M0–M6 core scaffolding); Antigravity (convention expansion, invariants, batch/audit/API/UI, debugging).
- **Diagnosed Flaws & Fixes:**
  1. **Bracket Rounding Overflow (`SpreadSolver`):** `HALF_EVEN` rounding of `10 - maxRate` at 12 decimals pushed `rate + spread` to `10.000000000000137 > 10`. **Fix:** Applied directional rounding (`CEILING` on `low`, `FLOOR` on `high`).
  2. **Zero-Coupon Simple-Interest Bug (`PERIODIC_SIMPLE_LAST_PERIOD`):** Randomized invariant testing triggered a negative simple-interest base on multi-year zero-coupon bonds. **Fix:** Restricted simple-interest discounting on zero-coupon bonds to the final notional period (`n0 <= 1`).
