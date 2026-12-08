# CADM-07 Browser Demo Runbook (DEV)

## URL

- Desk: http://localhost:3000/college/audit-compliance
- Login: http://localhost:3000/login

## Start

```powershell
powershell -ExecutionPolicy Bypass -File scripts/dev/stop_stack.ps1
powershell -ExecutionPolicy Bypass -File scripts/dev/start_stack.ps1
```

Wait until UI `:3000`, gateway `:8080`, CADM-07 `:8113`, and STM-06 `:8098` are healthy.

Optional headed automation:

```powershell
node scripts/demo/cadm07_live_headed.mjs
```

Artifacts land in `docs/cadm/cadm-07/evidence/headed-live/`.

## Authentication

Use accounts from `.env.audit` (never commit passwords):

| Role | Email (typical) | Purpose |
|---|---|---|
| R04 College Admin | `campxsync@gmail.com` | History, search, checklist, submit, grants, ZIP |
| R05 Principal | principal email in `.env.audit` | Denied on history/search/checklist |
| R10 Faculty | `faculty.campx@gmail.com` | Assigned review only |
| R31 Registrar | registrar pilot email | Approval / college-wide |
| R08 HOD | HOD email | Department-scoped export denials |

Dev shortcut: `/api/auth/test-session?role=college_admin` (and other roles) when enabled locally.

## Scope notes

- DEV project only: `azulbaxszsqxymqmlwfe`
- Retention duration remains owner-unconfigured (`CADM07_EVIDENCE` has no published days)
- Enforcement stays in Java / STM-06 / IAM — UI only orchestrates
- Evidence bytes are owned by STM-06 (`student-documents` bucket). CADM-07 signs HMAC to `:8098`.
- ZIP export from the desk scopes to the active submission/document; college-wide export fails closed if any authorised object is missing in storage.

## Headed demo evidence

- Script: `node scripts/demo/cadm07_live_headed.mjs`
- Results: `docs/cadm/cadm-07/evidence/headed-live/RESULTS.json`
- Video/screenshots: same folder (`*.webm`, `*.png`)
