# G-RAM-01 / B4 — Wave D capacity assessment (2026-12-05)

**Host:** Windows development machine  
**Measurement method:** `Win32_OperatingSystem` free/total RAM + live supervisor start/health/respawn/stop  
**Do not equate `-Xmx` with process RSS.**

## Measured host

| Metric | Value |
|---|---|
| Total visible RAM | **15.73 GB** |
| Free physical RAM (blocked window earlier) | **~1.15 GB** |
| Free physical RAM (remediation re-check) | **4.06–4.34 GB** before supervised start |
| `start_stack.ps1` free-RAM gate | **≥ 3.0 GB** |

## Supervisor expansion applied

`scripts/dev/start_stack.ps1` now includes Curriculum **8084**, Calendar **8089**, Learning Resources **8090**, Assessment **8091** in:

- `$targetPorts`
- launch blocks (`-Xms32m -Xmx96m`, postgres + internal auth)
- startup health waits (401/403 accepted where HMAC guards `/actuator/health`)
- watchdog `Ensure-Service` watches

`scripts/dev/check_stack.ps1` lists the same four services.  
`Ensure-Service` now checks **Listen** only so TIME_WAIT/FinWait after a kill cannot block respawn.

`stop_stack.ps1` already covered ports 8081–8097 (includes the four).

## Operational verification (post-remediation)

| Step | Result |
|---|---|
| Free RAM before start | **4.06 GB** (≥ 3.0 GB gate) |
| Supervised launch | ACD-02/07/08/09/10 all launched |
| Health | 8084 UP (401 HMAC), 8089 HEALTHY 200, 8090 HEALTHY 200, 8091 UP (401 HMAC), 8092 HEALTHY 200 |
| Watchdog sample | Killed Calendar PID on 8089 → supervisor respawned new listener; health `{"status":"UP","service":"ACD-07-AcademicCalendarService"}` |
| Stop | `stop_stack.ps1` killed supervisor first; ports 8084/8089/8090/8091/8092 cleared; free RAM returned ~**4.32 GB** |

## Decision

**G-RAM-01 / B4 = PASS**

Evidence: free physical memory **≥ 3.0 GB** at supervised start; four incremental ACD services supervised, health-checked, watchdog-respawn verified, and cleanly stopped.
