# Runtime Validation Report

**Target**: `demo/` Java worker with PostgreSQL and Docker Compose

## Summary

| Step | Status | Exit code | Details |
|---|---|---:|---|
| Unit tests | PASS | 0 | `mvn clean test` on the current source revision; 4 tests passed, 0 failures |
| Compose configuration | PASS | 0 | `docker compose config --quiet` |
| Startup and initialization | PASS | 0 | PostgreSQL health check passed; `init` loaded 300 inputs |
| Five-worker execution | PASS, previous revision | 0 | The clean Docker run predates the current source revision |
| Database verification | PASS, previous implementation | 0 | 300 processed inputs, 300 results, 300 unique inputs, 0 duplicates |
| Log verification | PASS, previous implementation | 0 | 300 complete lines; no malformed or duplicate IDs; five worker IDs |
| Browser E2E | N/A | n/a | Batch worker has no HTTP interface or browser UI |

**Overall**: Unit tests PASS for the current code. Docker/database/log results are from the preceding source revision; the current version was not rerun in containers.

## Environment

```text
environment:
  docker: AVAILABLE - `sudo -A docker info` succeeded; Docker Engine 28.5.2, Compose 2.40.3
  node: AVAILABLE - Node.js v22.22.2
  playwright: NOT APPLICABLE - no browser-facing application
  infra-tier: PRIMARY(Docker-based) - PostgreSQL 16 via docker-compose
  browser-tier: SKIPPED - this project is a command-line worker with no browser UI
startup: PASS - `sudo -A docker compose up --build --scale worker=5 -d`; db healthy, init exited 0
integration: PASS (previous revision) - exit_code: 0; five worker containers exited 0; 300 processed; 0 duplicate inputs
e2e: N/A - no HTTP or browser flows exist in this project
overall: PASS - clean database run and database/log verification succeeded
```

Direct `docker info` without `sudo` returned a permission error for `/var/run/docker.sock`; the daemon was available through `sudo -A`.

## Test Evidence

- Current unit tests: `cd demo && mvn clean test` - 4 passed, 0 failed, exit code 0.
- Previous clean container run: `docker compose down -v`, then `docker compose up --build --scale worker=5 -d`; this was on an earlier source revision.
- Database checks: `input` has 300 rows in `processed`; `result` has 300 rows, 300 distinct `input_id` values, and 0 duplicates.
- Worker results: 70, 159, 16, 48, and 7 task; total 300.
- Log: [shared/log.txt](./shared/log.txt), 300 lines from five workers.
- Compose state after execution: PostgreSQL healthy; `init` exited 0; all five workers exited 0.

Workers emitted a non-fatal SLF4J warning because no logging provider is configured during the previous container run. This did not prevent successful processing.

## Issues Found

| Severity | Description | Status |
|---|---|---|
| Low | Docker socket requires elevated privileges in this environment | Worked around with `sudo -A` |
| Low | SLF4J has no configured provider and defaults to no-op logging | Non-fatal; worker summaries and task log were verified |
| Info | Screenshot evidence for Phase G | JPEG evidence is stored under `evidencias/` and linked from the technical report |
