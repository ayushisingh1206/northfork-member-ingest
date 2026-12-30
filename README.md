# Northfork Health Partners ACO - Member Ingest Service

Idempotent Spring Boot 3.4 (Java 17) service that ingests Northfork ACO member exports and recent claims into PostgreSQL, reconciles gap closures, enforces outreach compliance, serves prioritized care-manager call lists, and persists contact outcomes safely across restarts.

## Tech Stack
- **Runtime**: Java 17, Spring Boot 3.4.1, Spring Data JPA, Hibernate (`ddl-auto: validate`)
- **Database**: PostgreSQL (production on Render) and H2 in PostgreSQL mode (automated tests), Flyway migrations
- **Packaging**: Multi-stage Alpine Docker image running as non-root `appuser`

## Run Steps

### Local Tests (H2, no DB setup needed)
~~~bash
./mvnw test
~~~

### Local Docker Run (with PostgreSQL)
~~~bash
docker build -t northfork-member-ingest .
docker run -p 8080:8080 \
  -e PORT=8080 \
  -e DATABASE_URL="jdbc:postgresql://host.docker.internal:5432/northfork" \
  -e APP_AUTO_INGEST_ON_STARTUP=true \
  northfork-member-ingest
~~~

### Environment Variables
| Variable | Purpose | Default |
|---|---|---|
| `PORT` | HTTP listen port | `8080` |
| `DATABASE_URL` | PostgreSQL connection URL | local default |
| `APP_TENANT_ID` | Tenant identifier for isolation | `northfork-aco` |
| `APP_AUTO_INGEST_ON_STARTUP` | Run idempotent v1 seed on startup | profile-dependent |
| `APP_API_KEY` | Optional key required on `POST /v1/*` (`X-API-Key` or Bearer) | empty (disabled) |

## API Endpoints
| Method & Path | Description |
|---|---|
| `GET /` or `GET /admin` | Minimal HTML admin status rollup and latest ingest run summary |
| `GET /healthz` | Liveness probe |
| `GET /readyz` | Readiness probe checking database connectivity (`SELECT 1`) |
| `GET /v1/summary` | Aggregate counts, compliance breakdown, care-manager rollups, latest run |
| `GET /v1/members` | Paginated golden members (filters: `careManager`, `contactable`, `riskLevel`) |
| `GET /v1/members/prioritized` | Eligible, contactable members with open gaps sorted deterministically |
| `GET /v1/members/suppressed` | Members blocked from outreach with `suppressionReason` |
| `GET /v1/members/{memberId}` | Full member record, claims, logged outcomes, and audit trail |
| `GET /v1/outcomes` | Recent logged contact outcomes (optional `memberId` filter) |
| `POST /v1/outcomes` | Idempotent outcome write (`Idempotency-Key` header; 409 for suppressed members) |
| `POST /v1/ingest` | Trigger idempotent ingest run (`version`, optional `dataDir`, `Idempotency-Key`) |
| `GET /v1/ingest/runs` | Recent ingest run history and counters |
| `GET /v1/ingest/rejects` | Rejected malformed records from ingest batches |

## Assumptions & Merge Rules
1. **Identity & Deduplication**: Members are keyed uniquely on `(tenant_id, member_id)`. Synthetic phone numbers collide across unrelated people, so phone numbers are not used as merge keys.
2. **Compliance Overrides (Fail-Closed)**:
   - Any non-null `deceased_date` marks `contactable = false` (`DECEASED`).
   - `do_not_contact = true` marks `contactable = false` (`DO_NOT_CONTACT`), overriding any `phone`/`sms` opt-in flags.
   - If both `pref_phone` and `pref_sms` are `false`, `contactable = false` (`NO_CONSENTED_CHANNEL`).
   - Suppressed members stay stored for audit/lookup, are excluded from `/v1/members/prioritized`, and return HTTP `409 COMPLIANCE_CONFLICT` on `POST /v1/outcomes`.
3. **Closed Gaps**: Only claims with `note = "closes_gap"` close matching open gap codes. Informational claims (`A1C-LAB`, `FLU`, `AWV`) are stored for visibility but do not close gaps.
4. **Priority Ordering**: Eligible members (`contactable = true` and `open_gaps_count` at least 1) sort by: `risk_level` (`Very High`, `High`, `Moderate`, `Low`), then open gap count descending, then oldest `last_contact_at` (`null` never-contacted first), then `member_id` ascending. Invalid phones and `wrong_number` outcomes remain flagged via `reachable = false`.
5. **Idempotency & Concurrency**: Re-running `/v1/ingest` with the same `Idempotency-Key` replays the recorded `IngestRun`; re-running with a new key skips unchanged records and deduplicates claims via a unique constraint. `POST /v1/outcomes` enforces tenant-scoped idempotency keys and uses `PESSIMISTIC_WRITE` row locks on the golden member row. API-logged outcomes overwrite `last_contact_at` only when equal to or newer than the stored timestamp.
6. **Schema Evolution Readiness**: Source parsing sits behind the `SourceExportAdapter` interface (`OrchardV1Adapter` for `v1`) so a future schema version plugs in without changing persistence or merge logic.

## Data Issues Identified (Audited Dataset)
- **112 unique members** across `members_page_1.json` through `members_page_3.json`; 0 duplicate `(first_name, last_name, birth_year)` combinations.
- **Shared synthetic phones**: Multiple unrelated members share `555-01xx` phone numbers, ruling out phone-based deduplication.
- **Compliance conflicts (13 suppressed, 99 contactable)**: 3 deceased members and 10 `do_not_contact` members; some `do_not_contact` records still carry `phone`/`sms` set to `true`.
- **Phone quality**: 4 records have missing or malformed phone numbers (normalized to `null`, `phone_valid = false`).
- **Claims (8 total)**: 4 `closes_gap` claims (`GSD`, `EED`) with post-snapshot service dates and 4 `informational` claims (`A1C-LAB`, `FLU`, `AWV`).
- **Zero open gaps**: 0 members arrive with an empty `open_gaps` array in the raw export.

## Cuts / Out of Scope
- No full care-manager worklist frontend UI (minimal read-only HTML admin status view only at `/` and `/admin`).
- Bundled JSON source fixtures are ingested from the classpath rather than polling external SFTP/HTTP endpoints.
- Single-instance `ReentrantLock` serializes ingest runs locally (row-level DB locks protect concurrent member writes).
- Optional shared API key (`APP_API_KEY`) rather than full OAuth2/OIDC RBAC.
- Only the `v1` source adapter is implemented (`v2` can be added against `SourceExportAdapter`).

## Scaling Note (100x Volume)
At 100x scale (hundreds of thousands to millions of members across multiple ACO tenants), three areas in this implementation would change first:

1. **Ingest Execution & Concurrency**: Today ingest runs synchronously inside an HTTP request guarded by an in-memory `ReentrantLock` and reads bundled JSON files. At scale, ingest should become an asynchronous worker job triggered via a queue (SQS/Kafka or a DB-backed job table), reading streamed or chunked NDJSON/Parquet pages from object storage with JDBC batch upserts (`INSERT ... ON CONFLICT`). The in-memory lock should be replaced with PostgreSQL advisory locks (or a lease row per tenant) so multiple replicas stay coordinated.
2. **Query & Prioritization Performance**: `MemberQueryService` currently loads tenant rows into memory to filter, score, and sort prioritized lists. At scale, this should move into SQL using composite/partial indexes (for example `(tenant_id, care_manager, risk_rank DESC, open_gaps_count DESC, last_contact_at ASC NULLS FIRST) WHERE contactable = TRUE AND open_gaps_count > 0`) with cursor-based pagination and cached or materialized rollups for `/v1/summary`.
3. **Storage, Multi-Tenancy & Compliance Audit**: Partition `contact_outcomes`, `recent_claims`, and `member_audit_events` by `tenant_id` or time, add PostgreSQL Row-Level Security (RLS) for hard tenant isolation, enforce managed OAuth2/OIDC RBAC with per-user audit trails, and offload immutable compliance logs to append-only archival storage. Add dead-letter alerting and Prometheus/OpenTelemetry metrics on ingest lag, rejection spikes, and compliance conflict counts.
