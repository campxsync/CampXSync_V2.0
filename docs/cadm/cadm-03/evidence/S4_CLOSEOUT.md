# CADM-03 S4 close-out (US-039..042)

## Evidence

| Story | Artifact |
| --- | --- |
| US-039 audit | `frontend/.../access/audit`, `GET /api/v1/cadm/03/audit-trail`, `docs/cadm/cadm-03/evidence/s4/r04_audit_trail.png` |
| US-039 review | `frontend/.../access/review`, `GET /api/v1/cadm/03/access-review` |
| US-040 UX | `cadm03ErrorMessage` in `Cadm03UiStates.tsx`; headed R08/R28 403 in `docs/cadm/cadm-03/evidence/s2/` |
| US-040 notifications | Overview `cadm03-notification-queue`; `GET /notifications` |
| US-041 personas | `docs/cadm/cadm-03/evidence/s1/` + `s2/r28_forbidden.png` |
| US-008 IADM-08 | **Gap:** zero `CADM03_%` rows in `audit.events` until first live mutation on DEV; search desk `/institution/operations` (IADM-08) when events exist |
| US-016 R28 | `docs/cadm/cadm-03/evidence/s2/r28_forbidden.png` |

## Tests (this slice)

- `mvn test -pl services/administration-services/cadm-03-roles-access-service` — **23** tests, 0 failures
- `Cadm02NoRoleGrantPathTest` — pass
- `cd frontend; npx tsc --noEmit` — 0 errors

## Demos

- `node scripts/demo/cadm03_s2_s3_headed.mjs` → `docs/cadm/cadm-03/evidence/s2/DEMO.md`
- `node scripts/demo/cadm03_s4_headed.mjs` → `docs/cadm/cadm-03/evidence/s4/DEMO.md`