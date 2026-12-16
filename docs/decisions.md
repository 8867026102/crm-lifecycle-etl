# Decisions, trade-offs and operations

- Fixed business date: `2026-11-16`, configurable through `etl.as-of-date`.
- Warehouse: embedded H2 file database. No credentials or external service required. Tables are created by `schema.sql`.
- Idempotency: each run transactionally clears the target tables and reloads the current five extracts. Re-running does not append duplicates. For production-scale data, replace full refresh with source watermark/change tracking and merge/upsert.
- Duplicate leads: normalize email to lowercase, keep the earliest-created valid record, and map duplicate source lead IDs to the canonical ID before loading child rows.
- Quarantine: unusable lead and child records are written to both `quarantine` and `output/rejects.csv` with source file, source record ID, lead ID and reason. Nothing rejected by implemented validation is silently discarded.
- Activity scoring: explicit-intent activities have higher weights; scores cap at 100. The weights and thresholds are assumptions, not facts supplied by the business.
- Routing precedence is documented in `lifecycle_design.md`; one route is produced for each clean lead.
- Run: `mvn spring-boot:run`, then `POST http://localhost:8086/api/etl/run`. The endpoint response reports row counts. Queue CSVs and rejects are written under `output/`.
- Detect bad runs: monitor source/clean/reject counts, compare with historical ranges, alert on missing files, sudden reject-rate increases, empty queues, DB exceptions or test failures. Preserve each run's counts and timestamps in `pipeline_run`.
- Rule changes: version the rule configuration and persist a `rule_version` and `as_of_date` with daily snapshots. Do not overwrite historical snapshots; run new rules prospectively and make backfills explicit and auditable.
- Security: sample data is synthetic. Keep the solution repository private as instructed. Do not add credentials, tokens or the employer's source repository as a remote.
- Future work: incremental CDC, configurable rule tables, snapshots/history, richer phone/country validation, structured reject payloads, metrics/alerts, and integration tests for every precedence edge case.
