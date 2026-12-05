# Fix-pass — Batch (:8086) and Timetable (:8087) startup proof

**Date:** 2026-12-05  
**Change:** `scripts/dev/start_stack.ps1` only — start ACD-04 Batch Management on **8086** and ACD-05 Timetable Management on **8087** the same way as Course Management (ACD-01). No service code change.

## Proof steps (one-shot; processes stopped)

1. Freed ports 8086 and 8087.
2. Generated `classpath.txt` via `mvn dependency:build-classpath` in each module (required by the startup script skip-guard).
3. Started with the same JVM args as `start_stack.ps1`:
   - `-Xms32m -Xmx96m`
   - `-Dcampx.persistence.mode=postgres`
   - `-Dcampx.internal.auth.enabled=true`
   - Batch main: `com.campx.academic.batch.BatchManagementApplication` port `8086`
   - Timetable main: `com.campx.academic.timetable.TimetableManagementApplication` port `8087`
4. **LISTEN:** TCP listen on 8086 = **True**; on 8087 = **True**.
5. **Probe:**
   - `GET http://127.0.0.1:8086/actuator/health` → **HTTP 200**
   - `GET http://127.0.0.1:8087/actuator/health` → **HTTP 200**
6. **Teardown:** stopped both processes; re-checked ports → **no leftovers** on 8086/8087.

## Script wiring

- Initial kill list includes **8086** and **8087**.
- Launch blocks after ACD-01 Course Management (classpath.txt skip-guard).
- Health wait probes `/actuator/health` (or skips wait when classpath missing).
- Supervisor `Ensure-Service` respawn when `classpath.txt` exists.
