# BondSphere

Institutional fixed-income bond pricing, zero-curve risk, and demand elasticity engine in **Java 21**, built with deterministic `BigDecimal` (`DECIMAL128`) valuation, bounded parallel batch execution, and SHA-256 audit replay persistence.

> **Synthetic Dataset Notice:** All bundled holiday calendars, INR zero-rate curves, demand price-quantity series, and generated portfolios are **synthetic demonstration inputs** tagged `SYNTHETIC`. BondSphere does not connect to live market-data feeds or assert regulatory certification.

---

## 1. Problem Statement and Objective

Built for **Problem Statement 1 — High-Precision Bond Pricing Engine** of the Yubi Engineering Campus Challenge, BondSphere addresses the requirements of an institutional fixed-income valuation core:

- Eliminate IEEE-754 binary floating-point rounding drift in coupon accruals, day-count fractions, and present-value discounting.
- Handle term-sheet parsing/validation, holiday-adjusted cash-flow schedules, multiple market conventions, yield and Z-spread solving, curve sensitivities, and log-log demand elasticity in one modular system.
- Enforce financial invariants post-valuation and guarantee deterministic, bit-reproducible audit replay under concurrent batch execution.

---

## 2. Key Capabilities

- **Term-Sheet Validation & Schedule Generation:** Single-pass error-aggregating `TermSheetParser`, immutable `BondTerms`, maturity-anchored schedules with end-of-month rules, and configurable business-day adjustment (`UNADJUSTED`, `FOLLOWING`, `MODIFIED_FOLLOWING`, `PRECEDING`).
- **Exact Rational Day-Count Arithmetic (`YearFraction`):** Supports `ACT_ACT_ICMA`, `ACT_365F`, `ACT_360`, `THIRTY_360_US_BOND` (ISDA 4.16(f)), `THIRTY_360_US_SIFMA` (with end-of-February rules), and `THIRTY_E_360` without premature rounding.
- **Deterministic Pricing & Root-Finding (`DECIMAL128`):**
  - Clean price, accrued interest, and dirty price under `PERIODIC_COUPON_PERIOD`, `DAY_COUNT_COMPOUNDED` (QuantLib-compatible on `ACT/360` and `ACT/365F`), and `PERIODIC_SIMPLE_LAST_PERIOD`.
  - Bracketed Newton-Raphson with analytic derivatives and bisection fallback across `[-0.99, 10]` for both `YieldSolver` and `SpreadSolver` (Z-spread).
  - Recurrence discounting (`DecimalMath.Discounter.factors`) over 50-digit series reductions.
- **Yield & Zero-Curve Risk Analytics:** Analytic Macaulay/modified duration, convexity, DV01, yield shock ladders, binary-search `ZeroCurve` interpolation with staleness checks, parallel shifts, curve twists, effective duration/convexity, and vertex **Key-Rate Durations (`KeyRateRisk`)**.
- **Demand Elasticity & Scenario Linkage:** Log-log OLS regression (`ln Q = alpha + beta ln P + e`) with Duan smearing factor, Student-$t$ confidence intervals, leverage, Cook's distance, externally studentized residuals, Durbin-Watson, and price-to-quantity scenario comparison.
- **Invariants, Batch Engine & Audit Replay:** Post-valuation `ValuationInvariantVerifier`, ArchUnit package isolation (`ArchitectureTest`), bounded fixed-thread-pool `BatchPricingEngine` preserving deterministic submission order, and canonical SHA-256 `AuditReplayService` backed by embedded **H2**.

---

## 3. Technology Stack

| Layer | Technology / Library | Pinned Version |
| --- | --- | --- |
| Language & Runtime | Java (JDK / JRE) | `21` |
| Build & Toolchain Enforcement | Maven Wrapper (`mvnw` / `mvnw.cmd`) & Enforcer | `3.9.16` |
| Web API & Static Workbench | Spring Boot (`spring-boot-starter-web`, `jdbc`) | `3.4.2` |
| Audit Ledger Persistence | Embedded H2 Database | `2.3.232` |
| Testing & Architecture Rules | JUnit Jupiter + ArchUnit | `5.14.4` / `1.3.0` |
| Web Dashboard UI | Server-free vanilla HTML5, CSS3, ES6 & inline SVG | — |
| External Reference Parity (Optional) | Python 3.11+ with QuantLib & NumPy/SciPy | `QuantLib 1.44` |

---

## 4. Dashboard Screenshots

Captured from the live running BondSphere web workbench (`serve` mode) using bundled synthetic demonstration inputs.

### Main Workbench Overview
<p align="center">
  <img src="docs/screenshots/dashboard-overview.png" alt="BondSphere main dashboard showing navigation tabs, telemetry strip, DEMO-A term-sheet inputs, DECIMAL128 pricing KPIs, and Price-Yield Shock Ladder SVG" width="880">
</p>
<p align="center">
  <em>Midnight navigation shell, live engine telemetry strip, single-pass validated term-sheet inputs, DECIMAL128 valuation KPIs, invariant check badge, and full nonlinear vs. linear duration Price–Yield Shock Ladder.</em>
</p>

### Core Valuation, Curve Risk, Demand & Batch Workflows

<table>
  <tr>
    <td width="50%" valign="top">
      <strong>1. Bond Pricing, Yield Solver &amp; Cash Flows</strong>
      <br><br>
      <img src="docs/screenshots/bond-pricing.png" alt="BondSphere Yield Solver output and 7-row holiday-adjusted Contractual Cash-Flow and Discounting Schedule" width="100%">
      <br><br>
      <em>Yield-to-maturity solver (<code>8.250000%</code> in 4 Newton iterations, 0 bisections) paired with the complete holiday-adjusted cash-flow schedule and exact rational compounding exponents.</em>
    </td>
    <td width="50%" valign="top">
      <strong>2. Zero Curve &amp; Key-Rate Duration Risk</strong>
      <br><br>
      <img src="docs/screenshots/curve-risk.png" alt="BondSphere synthetic INR zero curve from 1D to 30Y, effective duration, parallel and twist shocks, and Key-Rate Duration vertex bar chart" width="100%">
      <br><br>
      <em>Synthetic INR zero curve (<code>1D</code>–<code>30Y</code>), spread pricing, parallel/twist scenario shocks, and vertex Key-Rate Duration bars confirming additivity (<code>Effective Duration = Sum(KRD) = 2.582923</code>).</em>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <strong>3. Demand Elasticity &amp; OLS Diagnostics</strong>
      <br><br>
      <img src="docs/screenshots/demand-elasticity.png" alt="BondSphere log-log OLS demand elasticity diagnostics, statistical caveat banner, scenario simulator, and ln(Q) vs ln(P) regression plot" width="100%">
      <br><br>
      <em>Log-log OLS regression (<code>DEMO-A</code>, <code>beta = -1.5796</code>, <code>R² = 0.8642</code>, Durbin-Watson <code>2.053</code>), explicit observational statistical caveat, price-move quantity simulator, and fitted scatter plot.</em>
    </td>
    <td width="50%" valign="top">
      <strong>4. Batch Pricing &amp; Live Benchmarks</strong>
      <br><br>
      <img src="docs/screenshots/batch-audit.png" alt="BondSphere 500-bond bounded parallel batch valuation summary, live JVM throughput benchmark, and ordered batch preview table" width="100%">
      <br><br>
      <em>500-bond bounded fixed-pool batch execution (<code>0</code> failures, deterministic ordered preview table) alongside the warmed-up JVM single-thread vs. multi-thread latency and throughput benchmark.</em>
    </td>
  </tr>
</table>

### 5. H2 Audit Ledger & SHA-256 Replay Verification
<p align="center">
  <img src="docs/screenshots/audit-replay.png" alt="BondSphere H2 Valuation Audit and Replay Ledger showing Verified=PASS, InputHash=MATCH, OutputHash=MATCH, and SHA-256 hash records" width="880">
</p>
<p align="center">
  <em>Persistent H2 audit ledger storing canonical input/output SHA-256 hashes with live single-click replay parity verification (<code>Verified=PASS | InputHash=MATCH | OutputHash=MATCH</code>).</em>
</p>

---

## 5. Architecture Overview

BondSphere is structured as a modular Java 21 monolith in which all quantitative calculation packages remain strictly decoupled from Spring Boot, JDBC, HTTP serialization, and UI presentation (`ARCHITECTURE.md`). Automated **ArchUnit** rules in [`tests/java/com/bondsphere/ArchitectureTest.java`](tests/java/com/bondsphere/ArchitectureTest.java) fail the build if core pricing packages import Spring or SQL dependencies.

- **`com.bondsphere.domain` -> `daycount` -> `calendar` -> `schedule` -> `marketdata` -> `pricing` -> `risk` / `scenario` -> `validation` -> `audit` / `batch`:** Pure `BigDecimal` (`DECIMAL128`) and rational `YearFraction` calculation core.
- **`com.bondsphere.demand` / `analytics`:** Log-log OLS elasticity engine isolated behind `analytics.DemandImpactAnalyzer` as the explicit `BigDecimal` -> `double` statistical boundary.
- **`com.bondsphere.app`:** Unified dual-mode CLI dispatcher (`eval`, `price`, `solve-yield`, `batch`, `benchmark`) that runs without booting an HTTP server.
- **`com.bondsphere.persistence` & `api`:** Spring JDBC H2 implementation of `audit.AuditStore` and REST controllers (`/api/v1/*`) serving the static dashboard in `serve` mode.

See [`ARCHITECTURE.md`](ARCHITECTURE.md) for the complete package dependency matrix and design rationale.

---

## 6. Prerequisites

- **Required:** **Java Development Kit (JDK) 21** (`[21, 22)` enforced by `maven-enforcer-plugin`).
- **Not required:** Pre-installed Apache Maven — the pinned **Maven Wrapper (`3.9.16`)** is included (`mvnw`, `mvnw.cmd`, `.mvn/`).
- **Optional:**
  - **Docker:** A multi-stage [`Dockerfile`](Dockerfile) (`eclipse-temurin:21-jdk-jammy` build -> `eclipse-temurin:21-jre-jammy` runtime) is provided, **not required** for local execution, and **NOT VERIFIED** in the current environment because the local Docker daemon was unavailable.
  - **Python 3.11+:** Only needed if you run the standalone cross-check scripts in [`scripts/`](scripts/) (`scripts/requirements-reference.txt` pins QuantLib and NumPy/SciPy versions).
- **No external credentials:** No API keys, tokens, cloud accounts, or external databases are required.

---

## 7. Installation and Execution

Clone the repository and move into the project root:

```bash
git clone https://github.com/mansaakohli15/BondSphere.git
cd BondSphere
```

Understand the distinct execution workflows:

| Workflow | Purpose | Starts Web Server? |
| --- | --- | --- |
| **Maven Verification** | Compiles Java 21 sources, runs all 238 JUnit + ArchUnit tests, and packages the executable fat JAR | No |
| **CLI Evaluation (`eval`)** | Runs end-to-end sample pricing, Z-spread solve, KRD additivity, demand linkage, 1,000-bond batch, and SHA-256 replay check | No |
| **CLI Benchmarking (`benchmark`)** | Warms up the JVM and reports single-thread vs. multi-thread throughput and `p50`/`p95`/`p99` latencies | No |
| **Batch Pricing (`batch`)** | Executes bounded parallel valuation over a synthetic portfolio and prints ordered summary metrics | No |
| **Web Server & Dashboard (`serve`)** | Boots Spring Boot, initializes embedded H2 schema, exposes `/api/v1/*`, and serves the browser UI | Yes |

### Windows (PowerShell)

Build, run the full verification suite, and execute the end-to-end evaluation CLI:

```powershell
.\mvnw.cmd -B clean verify
if ($LASTEXITCODE -eq 0) {
    java -jar target\bondsphere-0.1.0.jar eval
}
```

Start the REST API and web dashboard on `http://localhost:8080` (pass `--server.port=<PORT>` if `8080` is busy):

```powershell
java -jar target\bondsphere-0.1.0.jar serve
```

### Linux / macOS

Build, verify tests, and run the evaluation CLI (or run `make run`):

```bash
./mvnw -B clean verify && java -jar target/bondsphere-0.1.0.jar eval
```

Start the REST API and web dashboard on `http://localhost:8080`:

```bash
java -jar target/bondsphere-0.1.0.jar serve
```

### Docker (Optional — Currently Unverified Locally)

> **Verification Notice:** `Dockerfile` is included for container workflows (`CMD ["eval"]`), but Docker image build and container execution are **NOT VERIFIED** because the Docker Engine daemon was unavailable during local verification.

Build and run the default evaluation workflow:

```bash
docker build -t bondsphere:0.1.0 .
```

```bash
docker run --rm bondsphere:0.1.0
```

Run the containerized REST API and web dashboard on port `8080`:

```bash
docker run --rm -p 8080:8080 bondsphere:0.1.0 serve
```

---

## 8. CLI Commands

Run against the packaged JAR after `clean verify`. Every command is synchronous and exits cleanly upon completion except `serve`.

**End-to-end evaluation suite** (pricing, curve/Z-spread/KRD, demand impact, 1,000-bond batch, SHA-256 audit replay):

```powershell
java -jar target\bondsphere-0.1.0.jar eval --count 1000
```

**Single-bond valuation and risk calculation** (`--id`, `--face`, `--redemption`, `--coupon`, `--issue`, `--maturity`, `--freq`, `--dc`, `--bdc`, `--settle`, `--comp`, `--conv`, `--yield`, `--notional`, `--calendar`):

```powershell
java -jar target\bondsphere-0.1.0.jar price --coupon 0.085 --dc ACT_ACT_ICMA --settle 2026-12-04 --yield 0.0825 --calendar SYNTHETIC
```

**Yield-to-maturity solver from target clean price:**

```powershell
java -jar target\bondsphere-0.1.0.jar solve-yield --clean 100.65605579 --settle 2026-12-04 --calendar SYNTHETIC
```

**Bounded parallel batch portfolio pricing:**

```powershell
java -jar target\bondsphere-0.1.0.jar batch --count 1000 --threads 8
```

**JVM throughput and latency percentile benchmark (`p50`, `p95`, `p99`):**

```powershell
java -jar target\bondsphere-0.1.0.jar benchmark --count 2000
```

**Start REST API, embedded H2 database, and interactive dashboard:**

```powershell
java -jar target\bondsphere-0.1.0.jar serve
```

**Print CLI usage help:**

```powershell
java -jar target\bondsphere-0.1.0.jar help
```

---

## 9. REST API Endpoints

Available when running in `serve` mode at `http://localhost:8080` (dashboard UI at `/`):

| Method | Endpoint | Purpose |
| --- | --- | --- |
| `GET` | `/api/v1/health` | Returns engine status, Java version, active calendar/curve IDs, and H2 audit count |
| `GET` | `/api/v1/samples` | Returns synthetic dataset notice, calendar ID, curve snapshot, and demand instrument IDs |
| `POST` | `/api/v1/bonds/price` | Validates term sheet, computes prices/risk/shock ladder, checks invariants, records SHA-256 audit entry |
| `POST` | `/api/v1/bonds/solve-yield` | Solves YTM from `targetCleanPer100` and returns convergence counts plus risk measures |
| `POST` | `/api/v1/curves/price` | Prices bond on zero curve, optionally solves Z-spread, computes KRD/parallel/twist shocks & demand linkage |
| `POST` | `/api/v1/batch/price` | Executes bounded-pool batch valuation (up to 5,000 synthetic bonds, up to 32 threads) |
| `GET` | `/api/v1/audit` | Lists recent audit records from H2 (`?limit=25`, clamped `1..200`) |
| `POST` | `/api/v1/audit/{auditId}/replay` | Recomputes valuation from stored inputs and verifies SHA-256 input/output parity |
| `GET` | `/api/v1/demand/models` | Returns fitted log-log OLS elasticity models and diagnostics |
| `GET` | `/api/v1/demand/series/{instrumentId}` | Returns raw synthetic price-quantity observations for `instrumentId` |
| `POST` | `/api/v1/demand/compare` | Projects quantity shift and 95% slope band from `baselinePrice` to `scenarioPrice` |
| `GET` | `/api/v1/benchmark` | Runs live JVM pricing and solver benchmark (`?count=1000`, clamped `50..5000`) |

---

## 10. Configuration and Environment Variables

All environment variables are **optional** and defined in [`src/main/resources/application.properties`](src/main/resources/application.properties) (with a reference template in [`.env.example`](.env.example)):

| Variable | Default | Mandatory | Purpose |
| --- | --- | --- | --- |
| `PORT` | `8080` | No | HTTP server port in `serve` mode (can also pass `--server.port=<PORT>`) |
| `BONDSPHERE_DB_URL` | `jdbc:h2:mem:bondsphere;DB_CLOSE_DELAY=-1` | No | H2 JDBC connection URL (use `jdbc:h2:file:./data/bondsphere` for disk persistence; `./data/` is gitignored) |
| `BONDSPHERE_DB_USER` | `sa` | No | H2 database username |
| `BONDSPHERE_DB_PASSWORD` | *(empty)* | No | H2 database password |

> **How Environment Overrides Work:** Spring Boot does **not** automatically read a local `.env` file. Copying `.env.example` to `.env` alone will not override defaults when running `java -jar ... serve`. Instead, export variables in your shell (`$env:PORT = "9090"` on PowerShell; `export PORT=9090` on Linux/macOS), pass Spring Boot CLI flags (`--server.port=9090`), or pass `--env-file .env` if running via Docker. `.env` is excluded in [`.gitignore`](.gitignore).

---

## 11. Repository Structure

```text
.
├── .env.example              # Safe local environment configuration template
├── .mvn/                     # Maven Wrapper 3.9.16 distribution configuration & SHA-256
├── ARCHITECTURE.md           # Package layers, dependency boundaries & design decisions
├── Dockerfile                # Multi-stage Java 21 build + JRE runtime image definition
├── Makefile                  # Linux/macOS shortcuts (build, test, run, serve, benchmark)
├── README.md                 # Project documentation and execution guide
├── SUBMISSION.md             # Technical challenge report (<= 800 words)
├── docs/                     # Convention notes, known limitations, and dashboard screenshots
│   └── screenshots/          # Captured PNG screenshots from the live dashboard
├── mvnw / mvnw.cmd           # Cross-platform Maven Wrapper executables
├── pom.xml                   # Pinned Maven build, dependencies, and Java 21 / Maven 3.9.16 enforcer
├── scripts/                  # Standalone QuantLib 1.44 & NumPy/SciPy reference verification scripts
├── src/                      # Production Java source code, SQL schema, resources & static UI
└── tests/                    # JUnit 5, QuantLib/SciPy parity, invariant, ArchUnit & REST API tests
```

---

## 12. Testing and Quantitative Validation

Run the full build and offline test suite cleanly:

```powershell
.\mvnw.cmd -o -B clean verify
```

On Linux/macOS:

```bash
./mvnw -o -B clean verify
```

What the suite verifies (**238 tests total** across unit, integration, architecture, and reference checks):

- **External QuantLib 1.44 Parity (`ReferenceCasesTest`):** Cross-checks accrual fractions, schedules, clean/dirty pricing under `DAY_COUNT_COMPOUNDED` (`ACT/360` and `ACT/365F` within `1E-9`), and `THIRTY_360_US_SIFMA` / `THIRTY_360_US_BOND` cases generated via [`scripts/quantlib_reference.py`](scripts/quantlib_reference.py).
- **NumPy / SciPy OLS Parity (`LogLogRegressionTest`, `PredictionTest`):** Validates slope, intercept, Student-$t$ intervals, leverage, Cook's distance, studentized residuals, Durbin-Watson, and smearing against [`scripts/demand_reference.py`](scripts/demand_reference.py).
- **Financial Invariants & Fuzzing (`ValuationInvariantTest`):** Verifies `dirty = clean + accrued`, `dirty = sum(PV)`, bounded accrual, positive discount factors, price-yield monotonicity, KRD sum additivity (`|sum(KRD) - EffDur| < 1e-3`), and tampered cash-flow rejection.
- **Architectural Boundaries (`ArchitectureTest`):** Enforces via ArchUnit that calculation packages contain zero Spring or JDBC dependencies.
- **End-to-End API & Audit Tests (`BondSphereApiTest`):** Exercises `/api/v1/health`, `/api/v1/bonds/price`, `/api/v1/audit/{id}/replay`, and `/api/v1/batch/price` against Spring MockMvc + H2.

---

## 13. Known Limitations

See [`docs/known-limitations.md`](docs/known-limitations.md) for full details (L1–L9). Key scope boundaries include:

- **Fixed Bullet Bonds Only:** Irregular first/final stubs, ex-dividend record dates, floating-rate, callable, puttable, sinking-fund, and inflation-linked structures are out of scope.
- **Regulatory Conventions:** BondSphere does not claim universal SEBI or FIMMDA regulatory compliance; SEBI corporate-bond leap-year Actual/Actual specifics remain unverified against live market quotes.
- **Zero-Curve & Spread Simplifications:** Zero curves accept zero rates directly (no par-yield bootstrapping) with linear time interpolation (`ACT/365F` or `ACT/360`), and `SpreadSolver` solves a single constant Z-spread rather than a term structure of spreads.
- **Demand Elasticity Scope:** Single-regressor observational OLS reports statistical association with explicit warnings rather than causal demand response or HAC/IV controls.

---

## 14. Synthetic Dataset Disclaimer

All bundled data files—including holiday calendars (`src/main/resources/synthetic-holidays.txt`), the INR zero-rate curve (`src/main/resources/synthetic-inr-demo.curve`), demand observations (`src/main/resources/synthetic-demand-demo.txt`), and portfolio generators (`SampleDataLoader.syntheticPortfolio`)—are **synthetic** demonstration fixtures. Output values from CLI evaluation runs, REST API calls, and dashboard screenshots demonstrate deterministic engine behavior on synthetic inputs and must not be interpreted as live market quotes or investment advice.
