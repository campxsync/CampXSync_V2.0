# CampXSync HRM-07 Exit Management — Stitch MCP Design Reference

- **Stitch Project:** `projects/13163487919165686888` (*CampXSync HRM-07 Exit Management*)
- **Generated:** Gate G5 (pre-UI implementation, desktop `DESKTOP` layouts)

| Story | Workspace Route | Stitch Screen ID | Title |
| :--- | :--- | :--- | :--- |
| `US-034` | `/my/exit` | `54b92180ecea4041b5ec16fb493b237f` | CampXSync HRM-07 Exit Portal (`/my/exit`) |
| `US-035` | `/college/exit-management/cases` | `fb8d01ac603e41c8bae2c728609bb112` | CampXSync HRM-07 Separation Cases & Approvals Console |
| `US-036` | `/college/exit-management/clearances` | `cd6cf8e04f8148a1a8900ab808b7d88f` | CampXSync HRM-07 Multi-Department No-Due Clearances Desk |
| `US-037` | `/college/exit-management/closure` | `1a46875b89fa4b0398ff59c442710017` | CampXSync HRM-07 Exit Closure, IAM Revocation & Post-Exit Console |

## Design & Architecture Guardrails
- **Strict UI Independence:** All 4 Next.js workspaces call BFF routes under `/api/my/exit/*` and `/api/college/exit-management/*`, which proxy exclusively through API Gateway `/api/v1/hrm/07/*` (`:8080 -> :8121`) with **ZERO `@/lib/db` imports**.
- **Role Scoping:** `IT Manager (R41)` accesses `/college/exit-management/clearances` (`IT_ASSETS`) and `/my/exit`; `College Admin (R04)` sees strictly tier `E1` campus readiness; `Registrar (R31)` accesses escalated `E3` interviews only; `Auditor (R28)` is read-only with `E3` masked.
- **Verification:** `npx tsc --noEmit` (exit 0) + headed Playwright at `1440x900` across all 4 workspaces.
