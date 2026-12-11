# HRM-05 Payroll Fixation Service — Stitch Design Pack

- **Stitch Project ID:** `14335906385421342602`
- **Title:** `CampXSync HRM-05 Payroll Fixation Service`
- **Generated Screens (Desktop 1440×900, `GEMINI_3_8_FLASH`):**
  1. **HR Payroll Fixation, 2-Stage SoD Approval & Batch Sealing Console** (`/college/payroll-fixation/catalog`, `/fixations`, `/approvals`, `/batches`) — Pay Grades (Total CTC min/max bands), 2-Stage SoD Approval Queue (`R18` → `R17` → `R05`), pay-band exception badges, and `REGULAR`/`SUPPLEMENTARY` batch seal status with canonical SHA-256 & `FIN-06` ack badge (zero payslip/bank disbursement actions per `US-060`).
  2. **Employee Self-Service Compensation Portal** (`/my/compensation`) — Approved Salary Structure (`Gross Monthly`, `Total CTC Annual`, itemized components), Effective-Dated History timeline with `STM-06` Fixation Letter ref, Statutory Applicability Profile with masked `F4` `UAN`/`ESIC` (`********4321`), and Annual Tax Declaration submission card within active FY window (`HRM05-OD-09`, `US-051`).
- **UI Independence Conformance:** All screens proxy exclusively through Next.js BFF routes to API Gateway `/api/v1/hrm/05/*` (`:8080` → `:8119`) with zero `@/lib/db` SQL imports.
