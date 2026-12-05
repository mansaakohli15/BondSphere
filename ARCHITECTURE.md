# BondSphere: Architecture

A modular monolith built on Java 21 and Maven (`pom.xml`), keeping all financial calculation packages strictly independent of Spring Boot, JDBC, HTTP, and UI layers. Dependency boundaries are enforced automatically via ArchUnit in `tests/java/com/bondsphere/ArchitectureTest.java`.

## Package Layout under `com.bondsphere`

| Package | Responsibility | Dependencies |
| --- | --- | --- |
| `domain` | Term sheet parsing, enums, constructor validation | JDK only |
| `daycount` | Exact rational `YearFraction` across 6 conventions | `domain` |
| `calendar` | Weekend and configurable holiday business-day adjustment | `domain` |
| `schedule` | Unadjusted coupon periods, payment dates, contractual cash flows | `domain`, `daycount`, `calendar` |
| `marketdata` | `ZeroCurve` (binary-search linear interpolation), `Spread`, `CurveSnapshot`, `StalenessPolicy` | `domain`, `daycount` |
| `pricing` | Accrued interest, `YieldPricer`, `YieldSolver`, `CurvePricer`, `SpreadSolver`, `DecimalMath` | `domain`, `daycount`, `schedule`, `marketdata` |
| `risk` | Analytic Macaulay/modified duration, convexity, DV01, yield shock ladders | `pricing` |
| `scenario` | Curve parallel shifts, twists, effective duration/convexity, `KeyRateRisk` | `marketdata`, `pricing` |
| `validation` | Independent post-valuation financial invariant verifier (`ValuationInvariantVerifier`) | `domain`, `pricing`, `scenario` |
| `demand` | Log-log OLS regression, Student-t intervals, leverage/Cook's diagnostics | `marketdata.DataOrigin` |
| `analytics` | Connects repriced bond scenarios to demand elasticity models | `demand`, `pricing`, `risk`, `scenario` |
| `audit` | Canonical SHA-256 `InputHasher`, `AuditRecord`, `AuditStore`, `AuditReplayService` | Core calculation packages |
| `batch` | Deterministic ordered parallel valuation backed by bounded `ExecutorService` | Core calculation packages + `audit`, `validation` |
| `app` | CLI (`BondSphereCli`), `SampleDataLoader`, `BenchmarkRunner` | Everything above (no Spring/SQL) |
| `persistence` | H2-backed `JdbcAuditStore` implementing `audit.AuditStore` | `audit`, Spring JDBC, H2 |
| `api` | Spring Boot 3.4.2 REST controllers, DTOs, exception mapping, static dashboard | `app`, `persistence`, Spring Web |

## Key Design Decisions
- **Exact decimal arithmetic inside pricing:** All fixed-income pricing, yield solving, Z-spread solving, and curve discounting run in `BigDecimal` (`MathContext.DECIMAL128`, 50-digit internal series in `DecimalMath`). Recurrence discounting avoids redundant `exp()` evaluations across regular cash-flow schedules while preserving `DECIMAL128` accuracy.
- **Double conversion isolation:** Statistical OLS regression (`demand`) uses `double` precision; the sole conversion boundary from `BigDecimal` prices is `analytics.DemandImpactAnalyzer`.
- **Dual-mode fat JAR:** `App.main` executes CLI commands (`eval`, `price`, `solve-yield`, `batch`, `benchmark`) synchronously without starting Tomcat, and boots Spring Boot (`serve`) only when requested.
- **Bounded concurrency & deterministic ordering:** `BatchPricingEngine` uses a bounded fixed thread pool and preserves input submission order in `BatchValuationSummary`.
