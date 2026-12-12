# HRM-05 Payroll Fixation Service — Build Defaults & Locked Owner Decisions

*(Authoritative single copy for HRM-05 — updated for Correction Pass Part B, Part B2, and Stitch UI / Evidence Fix Pass.)*

| ID | Topic | Value / Behavior Applied in Build | Source |
|---|---|---|---|
| **HRM05-OD-01** | Statutory rates & slabs | **Moved to Finance (`FIN-06`)** (`US-013` retired `410 Gone`; zero slab rates in snapshot/canonical hash). `HRM-05` owns statutory applicability flags + encrypted/masked `UAN`/`ESIC` + PT `stateCode` only; snapshot carries nullable `statutory_rate_version_ref`. Employer-contribution preview labeled *"indicative; Finance statutory calculation is authoritative"*. | Owner-Approved (Part B2) |
| **HRM05-OD-02** | Retroactive revisions | Approved revisions with `effective_from < payPeriod` attach structured `arrear_metadata_json` to `hrm.fixation_snapshots` for `FIN-06` calculation. | Owner-Approved |
| **HRM05-OD-03** | Out-of-band fixations | Total CTC outside `[minCtc, maxCtc]` rejected (`422`) unless `exceptionFlag=true` + `exceptionJustification`, routing to `PENDING_EXCEPTION_APPROVAL` for **Registrar (`R31`)** approval (`hrm05.exception.approve`) before HR review / Principal approval. | Owner-Approved (Part B2) |
| **HRM05-OD-04** | `FIN-06` handoff & ack | Paginated `GET /integrations/fin06/batches/{payPeriod}` (`size <= 200`, excluding voided batches) + idempotent `POST .../ack` (`ACCEPTED` / `DISCREPANCY_REJECTED`). | Owner-Approved |
| **HRM05-OD-05** | Tax declarations | **Moved to `FIN-04` (Finance)** (`US-032..034`, `hrm05.self.tax.write`, and `TaxDeclarationVerified` retired `410 Gone`; tax tab removed from `/my/compensation`). `R04`/`R08` retain own-record salary view only (`hrm05.self.read`). | Owner-Approved (Part B2) |
| **HRM05-OD-06** | DEV DDL, RLS & IAM | `14` active + `3` dormant `hrm.*` `FORCE RLS` tables (`17` legacy `pay.*` untouched); `18` active V1.1 `hrm05.*` IAM keys (+ `1` retired `hrm05.self.tax.write` with 0 grants + `8` dormant legacy `hrm05.*` keys) + `R27` `SERVICE_CLIENT`. | Owner-Approved |
| **HRM05-OD-07** | 7–8+ yr retention/purge | `HELD` (`US-062`); zero hard-delete or automated purge jobs built. | HELD (Legal/Finance) |
| **HRM05-OD-08..15** | V1.1 Locked Decisions | CTC bands (`OD-08`), `R04`/`R08` self-service only (`OD-09`), `R28` masked default (`OD-10`), 2-stage SoD (`OD-11`), `HRM-01` owns PAN/bank (`OD-12`), `FIN-06` owns proration/math/net pay (`OD-13`), `SUPPLEMENTARY` batches (`OD-14`), `SALARY_HOLD` in `HRM-05` (`OD-15`). | V1.1 Locked |
| **F4 Key** | `CAMPX_HRM05_F4_ENCRYPTION_KEY` | Required outside local DEV (service refuses startup if missing in non-DEV); ciphertext tagged `kv1:v1:`; production KMS stays carry-over. | Build Default (Part B #11) |
| **Blueprint Path** | External Architecture Blueprint V1.1 | `D:\CampXSync\Documentation\HRMS\MicroServices\hrm_05_payroll_fixation_service_blueprint_v1_1.md` (PNG diagram regen in carry-over). | Recorded |
