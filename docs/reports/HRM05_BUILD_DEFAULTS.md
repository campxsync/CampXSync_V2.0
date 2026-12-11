# HRM-05 Payroll Fixation Service — Build Defaults & Locked Owner Decisions

| ID | Topic | Value / Behavior Applied in Build | Source |
|---|---|---|---|
| **HRM05-OD-01** | Statutory slabs | Tenant-configurable `EPF`/`ESI`/`LWF`/`NPS` slabs + mandatory `stateCode` on `PT` slabs (`hrm.statutory_slabs`) | Gate G1 Approved |
| **HRM05-OD-02** | Retroactive revisions | Approved revisions with `effective_from < payPeriod` attach structured `arrear_metadata_json` to `hrm.fixation_snapshots` for `FIN-06` | Gate G1 Approved |
| **HRM05-OD-03** | Out-of-band fixations | Total CTC outside `[minCtc, maxCtc]` rejected (`422 HRM05_OUT_OF_BAND`) unless `exceptionFlag=true` + `exceptionJustification` for `R05` | Gate G1 Approved |
| **HRM05-OD-04** | `FIN-06` handoff & ack | Paginated `GET /integrations/fin06/batches/{payPeriod}` (`size <= 200`) + idempotent `POST .../ack` (`ACCEPTED` / `DISCREPANCY_REJECTED`) | Gate G1 Approved |
| **HRM05-OD-05** | Employee tax declarations | Versioned per-FY submissions via `/my/compensation` gated by open `hrm.tax_declaration_windows` (`422 WINDOW_CLOSED`) | Gate G1 Approved |
| **HRM05-OD-06** | DEV DDL, RLS & IAM | `16` `hrm.*` `FORCE RLS` tables + `14` V1.1 `hrm05.*` keys + `R27` `SERVICE_CLIENT` template; `17` legacy `pay.*` & `8` legacy keys untouched | Gate G1 Approved |
| **HRM05-OD-07** | 7–8+ yr retention/purge | `HELD` (`US-062`); zero hard-delete or automated purge jobs built | HELD (Legal/Finance) |
| **HRM05-OD-08** | CTC bands | Pay grades bound Total CTC (`min_ctc <= max_ctc`); UGC pay matrix `HELD` (`US-064`) | V1.1 Locked |
| **HRM05-OD-09** | `R04` / `R08` posture | `0` admin/HR/dept `hrm05.*` grants; own-record `/my/compensation` self-service ONLY (`employee_id = core.current_employee_id()`) | V1.1 Locked |
| **HRM05-OD-10** | `R28` Auditor masking | Read-only audit trail & catalog with salary amounts masked (`[MASKED]`) by default; audited `hrm05.f4.unmask` | V1.1 Locked |
| **HRM05-OD-11** | 2-stage SoD approval | `R18` → `R17` review → `R05` approve (small-team `R17` → `R05`); `R05`-only delegation; legacy `R06` `hrm05.approve` not honored without active `R05` delegation | V1.1 Locked |
| **HRM05-OD-12** | `PAN`/bank vs `UAN`/`ESIC` | `PAN`/bank rejected (`422 HRM05_OWNED_BY_HRM01`); `UAN`/`ESIC` AES-256-GCM encrypted & masked by default | V1.1 Locked |
| **HRM05-OD-13** | `HRM-05` vs `FIN-06` math | `HRM-05` computes Gross & Total CTC + hands off slab versions/rates; `FIN-06` owns proration, monthly statutory math, net pay (`US-060`) | V1.1 Locked |
| **HRM05-OD-14** | `SUPPLEMENTARY` batches | Multiple `SUPPLEMENTARY` batches allowed alongside unique active `REGULAR` monthly batch per `(tenant_id, campus_id, pay_period)` | V1.1 Locked |
| **HRM05-OD-15** | `SALARY_HOLD` & loans | `SALARY_HOLD` managed in `HRM-05` with `R05` approval; loan EMIs/recovery caps remain in `FIN-06`; visiting faculty `HELD` (`US-064`) | V1.1 Locked |
| **Gateway Limiter** | `hrm05` rate-limit group | Agent default `60 req/min`, burst `20` (overrideable via `CAMPX_GATEWAY_RATE_LIMIT_HRM05` / `_BURST`) | Build Default |
| **F4 Key** | `CAMPX_HRM05_F4_ENCRYPTION_KEY` | AES-256-GCM key derived from env (falls back to `CAMPX_INTERNAL_SECRET` in local DEV; dedicated KMS key required for prod) | Build Default |
