# BondSphere

Institutional fixed-income pricing, curve risk, and demand elasticity engine in **Java 21**, built for **Problem Statement 1 (High-Precision Bond Pricing Engine)** of the Yubi Engineering Campus Challenge.

> **Dataset Notice:** All bundled calendars (`synthetic-holidays.txt`), curves (`synthetic-inr-demo.curve`), and demand series (`synthetic-demand-demo.txt`) are **synthetic** demonstration inputs, explicitly tagged `SYNTHETIC`.

---

## One-Command Evaluation Execution

### Option 1: Docker (Builds, verifies tests, and runs end-to-end evaluation)
```bash
docker build -t bondsphere:0.1.0 . && docker run --rm bondsphere:0.1.0
```
To start the REST API + H2 Ledger + Web Dashboard on `http://localhost:8080`:
```bash
docker run --rm -p 8080:8080 bondsphere:0.1.0 serve
```

### Option 2: Local JDK 21 + Maven Wrapper (No pre-installed Maven required)
On Linux / macOS:
```bash
make run
```
On Windows PowerShell:
```powershell
.\mvnw.cmd -B clean verify; if ($LASTEXITCODE -eq 0) { java -jar target\bondsphere-0.1.0.jar eval }
```

---

## Core Capabilities

- **Term-Sheet Validation & Schedules:** Immutable `BondTerms`, aggregated `TermSheetParser`, maturity-anchored schedules with automatic end-of-month handling, and configurable business-day adjustment (`UNADJUSTED`, `FOLLOWING`, `MODIFIED_FOLLOWING`, `PRECEDING`).
- **Day-Count Conventions (Exact `YearFraction`):** `ACT_ACT_ICMA`, `ACT_365F`, `ACT_360`, `THIRTY_360_US_BOND` (ISDA 4.16(f)), `THIRTY_360_US_SIFMA` (with EOM Feb rules), and `THIRTY_E_360`.
- **Deterministic Pricing & Solvers (`BigDecimal` / `DECIMAL128`):**
  - Clean, dirty, and accrued pricing under `PERIODIC_COUPON_PERIOD`, `DAY_COUNT_COMPOUNDED` (QuantLib-compatible for `ACT/360` & `ACT/365F`), and `PERIODIC_SIMPLE_LAST_PERIOD`.
  - Bracketed Newton-Raphson + bisection `YieldSolver` and zero-volatility `SpreadSolver` (Z-spread).
  - Zero-curve discounting with binary-search linear interpolation, staleness checks, parallel shifts, and twists.
- **Risk Analytics:** Analytic Macaulay/modified duration, convexity, DV01, yield shock ladders, effective curve risk, and vertex **Key-Rate Durations (`KeyRateRisk`)**.
- **Demand Elasticity:** Log-log OLS regression (`ln Q = alpha + beta ln P`), Student-$t$ intervals, leverage, Cook's distance, externally studentized residuals, Durbin-Watson, and scenario impact linkage.
- **Invariants, Batch, Audit & Web Workbench:**
  - Independent post-valuation `ValuationInvariantVerifier` + ArchUnit dependency enforcement.
  - Bounded-executor parallel `BatchPricingEngine` preserving deterministic submission order.
  - Canonical SHA-256 `AuditReplayService` persisted to embedded **H2** via JDBC, exposed through a Spring Boot REST API (`/api/v1/*`) and browser dashboard (`http://localhost:8080`).

---

## CLI Commands

```powershell
java -jar target\bondsphere-0.1.0.jar eval --count 1000
java -jar target\bondsphere-0.1.0.jar benchmark --count 2000
java -jar target\bondsphere-0.1.0.jar batch --count 1000 --threads 8
java -jar target\bondsphere-0.1.0.jar price --coupon 0.085 --dc ACT_ACT_ICMA --settle 2026-12-04 --yield 0.0825 --calendar SYNTHETIC
java -jar target\bondsphere-0.1.0.jar solve-yield --clean 100.65605579 --settle 2026-12-04 --calendar SYNTHETIC
java -jar target\bondsphere-0.1.0.jar serve
```

---

## Configuration & Environment Variables

No API keys, external accounts, or paid third-party services are required. All configuration variables are optional and carry safe local defaults (see [`.env.example`](.env.example)):

| Variable | Default | Purpose |
| --- | --- | --- |
| `PORT` | `8080` | HTTP port for `serve` mode |
| `BONDSPHERE_DB_URL` | `jdbc:h2:mem:bondsphere;DB_CLOSE_DELAY=-1` | Embedded H2 JDBC URL (use `jdbc:h2:file:./data/bondsphere` for disk persistence) |
| `BONDSPHERE_DB_USER` | `sa` | H2 database user |
| `BONDSPHERE_DB_PASSWORD` | *(empty)* | H2 database password |

---

## REST API Endpoints (`serve` mode)

| Method | Path | Description |
| --- | --- | --- |
| `GET` | `/api/v1/health` | Engine status and H2 audit count |
| `GET` | `/api/v1/samples` | Bundled synthetic calendar, curve snapshot, and demand IDs |
| `POST` | `/api/v1/bonds/price` | Price bond, compute risk & shock ladder, verify invariants, record H2 audit |
| `POST` | `/api/v1/bonds/solve-yield` | Solve yield-to-maturity from clean price |
| `POST` | `/api/v1/curves/price` | Zero-curve pricing, optional Z-spread solve, KRD, and demand impact |
| `POST` | `/api/v1/batch/price` | Bounded parallel batch pricing over synthetic portfolios |
| `GET` | `/api/v1/audit` | Recent SHA-256 valuation audit records from H2 |
| `POST` | `/api/v1/audit/{auditId}/replay` | Recompute and verify SHA-256 input/output parity for a stored audit record |
| `GET` | `/api/v1/demand/models` | Fitted log-log OLS elasticity models and diagnostics |
| `GET` | `/api/v1/demand/series/{id}` | Raw synthetic price-quantity observations for an instrument |
| `POST` | `/api/v1/demand/compare` | Simulate quantity impact between baseline and scenario prices |
| `GET` | `/api/v1/benchmark` | Run live throughput and latency percentile benchmark |

---

## Repository Structure

```text
.
├── README.md               # Execution instructions and API overview
├── SUBMISSION.md           # Technical engineering write-up (<= 800 words)
├── ARCHITECTURE.md         # Package boundaries and design decisions
├── Dockerfile              # Multi-stage Java 21 container build
├── Makefile                # One-command run / test / docker targets
├── pom.xml                 # Pinned Maven build and dependencies
├── mvnw / mvnw.cmd / .mvn/ # Pinned Maven Wrapper 3.9.16
├── docs/                   # Domain, convention, and limitation specifications
├── scripts/                # QuantLib 1.44 & NumPy/SciPy reference verification scripts
├── src/                    # Production source code and static dashboard UI
└── tests/                  # JUnit 5 unit, QuantLib parity, invariant, ArchUnit & API tests
```

See [docs/known-limitations.md](docs/known-limitations.md) for explicit market-convention boundaries and unresolved items.
