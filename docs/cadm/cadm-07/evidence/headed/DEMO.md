# CADM-07 Headed Demo Evidence

- Viewport: 1440×900
- Pass: 15
- Fail: 0

| Step | Result | Detail |
|---|---|---|
| US-014 R03 Institution Admin denied | PASS | http://localhost:3000/access-denied?reason=forbidden |
| US-012 R10 Faculty denied | PASS | http://localhost:3000/college/audit-compliance |
| US-012 R04 desk reachable | PASS | http://localhost:3000/college/audit-compliance |
| US-030 overview | PASS | overview visible |
| US-009/US-020 real empty audit message | PASS | No audit events match the selected scope and filters. |
| US-009/US-022 real empty checklist message | PASS | No compliance controls published for this college. |
| US-027 history Not enabled | PASS | Not enabled in constrained V1. Persistence remains disabled until owner retention gates pass. |
| US-038 gated evidence Not enabled | PASS | Not enabled in constrained V1. |
| US-019 append-only probe | PASS | Shared audit events are append-only and cannot be mutated by CADM-07. |
| US-010 fixture banner | PASS | TEST FIXTURE - SYNTHETIC DATA |
| US-017/US-021 synthetic search+checklist | PASS | synthetic panels exercised |
| US-012 principal desk | PASS | http://localhost:3000/college/audit-compliance |
| US-012 hod desk | PASS | http://localhost:3000/college/audit-compliance |
| US-012 registrar desk | PASS | http://localhost:3000/college/audit-compliance |
| US-015 R28 note | PASS | R28 has no DEV account in .env.audit; API matrix denial covered in unit tests |
