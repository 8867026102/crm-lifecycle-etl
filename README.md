# Furnishka CRM Lifecycle ETL — Java / Spring Boot

A Java implementation of the supplied CRM Lifecycle ETL assignment. It reads the five synthetic CSV extracts, validates and cleans records, de-duplicates leads by normalized email, remaps child records to canonical leads, quarantines unusable rows, calculates engagement scores, routes every clean lead to one lifecycle stage/team, loads an H2 relational warehouse, and writes team queue CSVs.

**Application port: 8086** · **Java: 17+** · **Build: Maven** · **Warehouse: H2 file database**

> Use this project in a private GitHub repository as required by the assignment. The included CSVs are the supplied synthetic data. Do not publish them or this solution publicly.

## 1. Requirements

- JDK 17 or newer
- Spring Tool Suite (STS) 4 with Maven support, or Maven 3.9+
- No database installation is required. H2 is embedded.
- No VS Code extensions are needed. This is intended to be opened in STS.

## 2. Open in STS (Spring Tool Suite 4)

1. Extract the ZIP to a folder such as `D:\CRM-Lifecycle-ETL`. Keep the complete `crm-lifecycle-etl-java` folder together; do not move `src`, `data`, or `pom.xml` separately.
2. Open **Spring Tool Suite**.
3. Choose **File → Import → Maven → Existing Maven Projects**.
4. Browse to the extracted `crm-lifecycle-etl-java` folder (the folder containing `pom.xml`).
5. Select the project and click **Finish**.
6. Wait for Maven dependencies to download. If prompted, choose **Update Project**.
7. Confirm **Project → Properties → Java Compiler** is set to Java 17 or newer, and **Project → Properties → Java Build Path → Libraries** uses a JDK (not a JRE).
8. If STS shows red error markers while dependencies are downloading: right-click the project → **Maven → Update Project…** → check **Force Update of Snapshots/Releases** → **OK**, then **Project → Clean**.

## 3. Run

In STS, right-click the project → **Run As → Spring Boot App**.

Or from Command Prompt opened in the project folder:

```bash
mvn clean test
mvn spring-boot:run
```

The application starts at `http://localhost:8086`.

The pipeline is explicitly triggered (it does not silently run during application startup):

```bash
curl -X POST http://localhost:8086/api/etl/run
```

In PowerShell:

```powershell
Invoke-RestMethod -Method Post -Uri "http://localhost:8086/api/etl/run"
```

The first run creates/loads the H2 warehouse and writes output files under `output/`. Repeating the POST performs a full refresh inside a database transaction, so it does not append duplicate rows.

## 4. API endpoints

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/api/health` | Health check |
| POST | `/api/etl/run` | Run the ETL pipeline |
| GET | `/api/analytics/stages` | Lead count per lifecycle stage |
| GET | `/api/analytics/workload` | Workload by team and priority |
| GET | `/api/analytics/renewal-value` | Contract value ending within 90 days |
| GET | `/api/analytics/source-performance` | SQL-or-better share by source |
| GET | `/api/analytics/high-severity-customers` | High-severity open ticket customers ranked by value |
| GET | `/api/analytics/warehouse-counts` | Loaded and quarantined row counts |

Example:

```bash
curl http://localhost:8086/api/health
curl http://localhost:8086/api/analytics/stages
```

H2 console (while app is running): `http://localhost:8086/h2-console`

- JDBC URL: `jdbc:h2:file:./data/warehouse/crmwarehouse`
- User: `sa`
- Password: *(blank)*

## 5. Input files

Place the five CSV files in `data/raw/`:

- `leads.csv`
- `activities.csv`
- `opportunities.csv`
- `orders.csv`
- `tickets.csv`

The supplied sample files are already included. The fixed business date is `2026-11-16` in `src/main/resources/application.properties`, making the results reproducible. Change `etl.as-of-date` only when intentionally running for another business date.

## 6. Outputs

The ETL run creates:

- `output/inside_sales_queue.csv`
- `output/enterprise_sales_queue.csv`
- `output/customer_success_onboarding_queue.csv`
- `output/service_queue.csv`
- `output/renewals_queue.csv`
- `output/win_back_queue.csv`
- `output/account_management_queue.csv`
- `output/marketing_nurture_queue.csv`
- `output/reactivation_queue.csv`
- `output/rejects.csv`

`output/analytics_results.md` contains the sample query results for the provided data. SQL answers are in `sql/analytics.sql`. Re-run the pipeline after changing input data to regenerate the queue and reject files.

## 7. Lifecycle design and assumptions

See `docs/lifecycle_design.md` for stages, entry conditions, ownership, score weights, precedence and business questions. See `docs/decisions.md` for cleaning, deduplication, idempotency, operational monitoring and rule-change handling.

## 8. Tests

Run `mvn clean test` (or right-click the project → **Run As → Maven test** in STS). Tests cover email/phone/date/currency cleaning and Spring application context startup. The routing precedence is implemented in `EtlService`; additional rule-by-rule integration tests are a recommended extension before production use.

## 9. Implementation notes / known limitations

- H2 is used as a local relational warehouse to avoid external credentials or setup. A production deployment can replace it with PostgreSQL/MySQL.
- Idempotency is implemented as a transactional full refresh, not incremental CDC.
- Phone validation retains digits and an optional leading plus; invalid-length values become blank rather than causing a lead to be rejected.
- A malformed child record is quarantined with its source file, record ID and reason. The raw row is retained as a serialized field map.
- The assignment is time-boxed; the assumptions in `docs/` should be discussed with the reviewer. This is a candidate solution, not a production-certified CRM system.
