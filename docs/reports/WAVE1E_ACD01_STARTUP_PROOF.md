# Wave 1E — Course Management (ACD-01) startup proof

**Date:** 2026-12-05  
**Change:** `scripts/dev/start_stack.ps1` only — start ACD-01 Course Management on port **8083** with the stack. No contract, schema, or Java code change in that service.

## Proof steps (one-shot; process stopped)

1. Freed port 8083.
2. Started with the same JVM args as `start_stack.ps1`:
   - `-Xms32m -Xmx96m`
   - `-Dcampx.persistence.mode=postgres`
   - `-Dcampx.internal.auth.enabled=true`
   - main class `com.campx.academic.course.CourseManagementApplication` port `8083`
3. **Health check:** TCP **LISTEN** on `127.0.0.1:8083` = **True** (ACD-01 has no `/health` or `/metrics` context).
4. **Probe:** `GET http://127.0.0.1:8083/api/v1/courses` → **HTTP 401 Unauthorized** (auth challenge; service is up).
5. **Teardown:** stopped the process; re-checked port 8083 and any `CourseManagementApplication` Java process → **no leftovers**.

## Script wiring

- Initial kill list includes **8083**.
- Launch block before ACD-03 Subject Management.
- Health wait includes `$crsReady` (LISTEN on 8083).
- Supervisor `Ensure-Service 8083` respawn when `classpath.txt` exists.
