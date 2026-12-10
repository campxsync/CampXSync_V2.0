# HRM-04 Performance Management — Gate G1 Approved Build Defaults

- **Target Environment:** DEV Supabase `azulbaxszsqxymqmlwfe` (`CampXSync-Architecture-Dev`), Port `:8118`, Gateway `/api/v1/hrm/04/*`.
- **Gate G1 Decisions Applied (`HRM04-OD-01`–`HRM04-OD-16`):**
  - `HRM04-OD-01` & `OD-09`: 5-point scale (`1.0–5.0`, `OS`/`EE`/`ME`/`NI`/`UN`), KRA weightages = `100%`, per-cycle reviewer weights (`self=0.20, manager=0.60, peer360=0.20`) with proportional redistribution when optional 360 raters are absent.
  - `HRM04-OD-02`: 360-degree peer identities masked (`P4`); minimum responder threshold default `3` before showing 360 aggregates (`US-060`).
  - `HRM04-OD-03`: Calibration by `R17`/committee; post-`FINALIZED` overrides require `R17` initiation + `R05` re-approval (`US-034`).
  - `HRM04-OD-04`: 14-day acknowledgment window (`FINALIZED -> ACKNOWLEDGED`) + formal appeal workflow (`US-035`).
  - `HRM04-OD-05`, `OD-07`, `OD-12`: Minimized `P2` projections for `HRM-05` (`/integrations/payroll/ratings`), `HRM-09` (`/integrations/training/skill-gaps`), `HRM-08` (`/integrations/analytics/summary`); privacy-safe `HRM-02`/`HRM-03` aggregates (zero leave types/reasons).
  - `HRM04-OD-06` & `OD-11`: 10 `hrm.perf_*` tables with `FORCE RLS`, explicit `R04` denial (`D-RBAC-M12`), append-only `hrm.perf_snapshots`, and additive IAM grants (`view.own` to 9 roles, `R31` `view+write.own`, `R05` `review`, `R04` = `0` grants).
  - `HRM04-OD-08`: Retention/erasure `HELD` (`US-049`).
  - `HRM04-OD-10` & `OD-16` (**Option b**): Dept-based routing (`staff->R08`, `R08/R17/R18/unassigned->R05`); `R05` own external approval recorded by `R17`; 3-actor separation + `HRM04-OD-16` Option (b) for `R05`-rated with extra `audit.events` entry; time-bounded `hrm.perf_delegations`.
  - `HRM04-OD-13`: `HRM-04` publishes probation/PIP outcomes without mutating `HRM-01`; idempotent/ordered `HRM-01` event consumer.
  - `HRM04-OD-14`: Manual phase transitions by `R17` + best-effort `NotificationAdapter` reminders.
  - `HRM04-OD-15`: SLO targets `p95 <= 500ms` (enrollment) / `<= 2s` (calibration).
