# CADM-02 — Closure Wave A Report

**Date:** 2026-12-01  
**Mode:** IMPLEMENT  
**Branch:** `feature/java-backend-integration`  
**HEAD at start:** `e802623023bac8e37ff9fa5bcf92bd9ba8a39879`  
**Environment:** DEV ONLY — `CampXSync-Architecture-Dev` / Supabase ref `azulbaxszsqxymqmlwfe` (`ACTIVE_HEALTHY`)  
**Push:** NOT GRANTED (local only)

---

## 1. Pre-flight repository and environment identity

| Check | Result |
|---|---|
| Repo path | `D:\CampXSync\CampXSync_V2.0` |
| Branch | `feature/java-backend-integration` |
| Baseline gap analysis | 14 COMPLETE / 25 PARTIAL / 3 HELD |
| Blueprint V1.1 | **FOUND** at `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CampXSync_CADM-02_Detailed_Blueprint_V1.1.md` |
| User stories CSV | **FOUND** |
| Uncommitted prior work | Preserved (stitch packs, evidence trees, classpath.txt noise) — not reset |
| DEV Supabase | Confirmed via MCP `list_projects` → `azulbaxszsqxymqmlwfe` only |

---

## 2. Stories addressed

| Item | Stories |
|---|---|
| R05 persona mapping | US-015–018, US-035/037 cells |
| Academic Modules / R08 | US-019, US-009 (blocked) |
| Stitch S01–S08 | US-006, US-015–034 (comparison index) |
| Auth lifecycle | US-023, US-024 (also US-014 capabilities honesty) |
| Guardrails film | US-026 |
| Partial failure film | US-028 |
| Live permission revoke | US-032 (stopped — owner decision) |
| Held untouched | US-040–042 |

---

## 3. Files changed (primary)

### Frontend (R05 view-only bucket)
- `frontend/src/lib/auth/resolve-role.ts` — distinct `principal` role; stop folding PRINCIPAL→`college_admin`
- `frontend/src/middleware.ts` — allow `/college/profile` + `/college/users*` for R05
- `frontend/src/lib/nav-config.ts`, `role-policy.ts`, `sidebar.tsx`, `topbar.tsx`, `app/page.tsx`
- `frontend/src/app/api/college/users/route.ts` — `principal` in VIEW roles only
- `frontend/src/components/cadm/Cadm02UiStates.tsx` — US-028 lifecycle fault options
- `frontend/src/app/(dashboard)/college/users/[id]/action/page.tsx` — lifecycle fault forwarding + timing copy

### Java (Auth ban/unban + lifecycle)
- `Cadm02SupabaseAuthAdapter.java` — deactivate/reactivate via `ban_duration` / `none`
- `Cadm02DomainService.java` — lifecycle sequence + partial-failure faults
- `PostgresUserProfileRepository.java` / `UserProfileRepository.java` — `updateAccountStatus`
- `DurableAuditWriter.java` — lifecycle intent/outcome actions
- `Cadm02Controller.java` — pass fault into lifecycle
- Tests: `Cadm02SupabaseAuthAdapterTest.java`, `IdempotencyAndVersionTest.java`

### Demo / evidence
- `scripts/demo/cadm02_wave_a_r05_headed.mjs`
- `scripts/demo/cadm02_wave_a_stitch_compare_headed.mjs`
- `scripts/demo/cadm02_wave_a_us026_us028_headed.mjs`
- Updated `cadm02_us023_headed.mjs`, `cadm02_us024_headed.mjs`
- Evidence under `docs/cadm/cadm-02/evidence/wave_a/`, `us023/`, `us024/`, `us026/`, `us028/`

---

## 4. Implementation summary

### A. R05 Principal
Root cause: middleware allowed only `/college/profile`; test-session PRINCIPAL fell through to `student`; JWT IAM path folded PRINCIPAL into `college_admin` (manage elevation risk).  
Fix: distinct `principal` UI bucket; CADM-02 view BFF allow-list; manage still R04-only at BFF + Java `iam.has_permission`.  
Headed: **6/6 PASS** — `evidence/wave_a/r05/DEMO.md`.

### B/C. R08 + Academic Modules
Authoritative Academic Modules department-scope contract **NOT FOUND**. Interim `iam.role_assignments.department_id` not promoted. R08 seed **not** created. Evidence: `US019_ACADEMIC_MODULES_CONTRACT.md`.

### D. Stitch S01–S08
Local Stitch PNGs compared to live headed captures (Stitch MCP screen list empty this session). Index: `evidence/wave_a/stitch/STITCH_RUNTIME_COMPARISON_INDEX.md` — **8/8 PASS** with documented chrome density diffs.

### E. US-023 / US-024
Supabase Auth Admin **does** support `ban_duration` / `none`. Adapter implemented; session revocation remains **NOT_SUPPORTED**. DEV default capture mode; live HTTP still gated by `CAMPX_CADM02_AUTH_LIVE`. Headed US-023 **5/5**, US-024 **3/3**.

### F. US-026
Additional headed: R31 manage surface refused; R03 ceiling/desk refused (`us026/DEMO_WAVE_A.md`). Last-admin / peer-admin / other-college remain unit-proven; dedicated action-panel films for those three exact rails still thin → stay PARTIAL.

### G. US-028
Filmed `profile-ok-auth-fail` and `auth-ok-profile-fail` with reconciliation flag + honest non-atomic copy. Owner still must define recovery workflow.

### H. US-032
Live key revoke **stopped** — shared `iam.role_permissions` mutation / missing per-user grant revoke contract. See `US032_LIVE_REVOKE_WAVE_A.md`.

---

## 5. DEV database operations

| Operation | Scope |
|---|---|
| Read-only probes | project identity; principal profile; status values; permission tables |
| Restorative write | `iam.user_profiles.status` restored to `ACTIVE` for faculty DEMO id after US-028 fault left `INACTIVE` |
| Schema / RLS / FORCE | **None** |
| Auth user destructive cleanup | **None** |

---

## 6. Automated test results

| Suite | Result |
|---|---|
| `mvn test -pl services/administration-services/cadm-02-user-management-service` | **PASS** (exit 0; Auth capture + prior suite) |
| `cd frontend; npx tsc --noEmit` | **0 errors** |

---

## 7. Headed browser test results

| Demo | Result |
|---|---|
| `cadm02_wave_a_r05_headed.mjs` | **6/6 PASS** |
| `cadm02_wave_a_stitch_compare_headed.mjs` | **8/8 PASS** (material chrome diffs noted) |
| `cadm02_wave_a_us026_us028_headed.mjs` | **5/5 PASS** |
| `cadm02_us023_headed.mjs` (updated) | **5/5 PASS** |
| `cadm02_us024_headed.mjs` (updated) | **3/3 PASS** |
| `cadm02_us015_headed.mjs` (regression) | **7/7 PASS** |

---

## 8. Stitch-to-browser comparison index

Path: `docs/cadm/cadm-02/evidence/wave_a/stitch/STITCH_RUNTIME_COMPARISON_INDEX.md`

Outstanding differences (all screens): denser live shell/nav vs Stitch calm canvas; brand token `#1F6FEB` retained. No redesign applied.

Stitch MCP `stitch_find screens` for project `7813714091171467349` returned **0 items** this session — local downloaded `screen.png` assets used as Stitch references.

---

## 9. Screenshots and evidence locations

| Artifact | Path |
|---|---|
| R05 | `docs/cadm/cadm-02/evidence/wave_a/r05/` |
| Stitch compare | `docs/cadm/cadm-02/evidence/wave_a/stitch/` |
| US-026/028 addendum | `docs/cadm/cadm-02/evidence/us026/DEMO_WAVE_A.md`, `us028/DEMO_WAVE_A.md` |
| US-023/024 | `docs/cadm/cadm-02/evidence/us023/`, `us024/` |

---

## 10. Security and tenant-isolation verification

- R05 cannot open non-profile/non-users college desks (headed forbidden).
- R05 cannot see invite/history nav; BFF manage roles exclude `principal`.
- Java still authorizes via `iam.has_permission` / guardrails.
- No FORCE RLS changes; no production/staging touch.
- Faculty profile accidentally inactivated by US-028 fault demo — restored to ACTIVE on DEV.

---

## 11. Stories moved to COMPLETE (evidence-backed)

Baseline preserved, then Wave A promotions where remaining ACs were only Stitch and/or R05 (not R08):

| ID | Reason |
|---|---|
| US-006 | Shell routes already met; S01–S08 runtime screenshots captured |
| US-016 | R05 headed + Stitch S02 |
| US-017 | R05 headed + Stitch S03 |
| US-020 | Prior headed + Stitch S04 |
| US-021 | Prior headed + Stitch S04 journey |
| US-022 | Prior headed + Stitch S03 |
| US-027 | Prior headed + Stitch S07 |
| US-029 | Prior headed + Stitch comparison coverage |
| US-030 | Prior headed + Stitch S08; R05 history hidden verified |
| US-033 | Prior headed + Stitch coverage |
| US-034 | Prior headed + Stitch S06 |

**Wave A COMPLETE count:** 14 + 11 = **25**  
**PARTIAL:** **14**  
**HELD:** **3** (US-040–042)

---

## 12. Stories remaining PARTIAL or HELD

| ID | Missing AC / blocker | Evidence available | Remaining | Dependency class |
|---|---|---|---|---|
| US-009 | R08 view grant probe | R04/R05/R31 probes | Seed R08 | Seed / contract |
| US-010 | Account category OWNER-OPEN; FORCE shared optional | Profile reuse proof | Owner decisions | Owner |
| US-015 | R08 headed | R04/R31/R03 + R05 Wave A | R08 seed | Seed |
| US-018 | R08 headed | R31/R03/R28 + R05 view | R08 | Seed |
| US-019 | Academic Modules scope + R08 headed | Interim filter + units | Contract + seed | Contract |
| US-023 | Live Auth ban optional; session revoke | Capture headed PASS | Live ban film; session revoke N/A or implement | Platform / owner |
| US-024 | Same as US-023 | Capture headed PASS | Same | Platform / owner |
| US-026 | Exact last-admin/peer/other-college action films | Units + R31/R03 surfaces | Dedicated films | Verification |
| US-028 | Reconciliation workflow undefined | Both partial faults filmed | Owner recovery decision | Owner |
| US-031 | R08 limited state | Panel 8 15/15 prior | R08 seed | Seed |
| US-032 | Live key revoke | DEV fault film | Owner-approved revoke path | Owner / IAM |
| US-035 | R08 + DB pen suite re-run | Matrix + R05 headed | R08; pen suite | Ops |
| US-036 | Fixture pack / cleanup execute | Dry-run script | Owner execute flag | Owner |
| US-037 | Mega checklist / R08 | Index of demos + R05 | R08; mega film or accept index | Owner |
| US-040–042 | CADM-03 | Held doc | CADM-03 contract | Held |

---

## 13. Outstanding owner decisions

1. D-02 Academic Modules vs interim department scope (+ D-04 R08 seed).  
2. D-03 Accept capture Auth ban as Demo-verified vs require `CAMPX_CADM02_AUTH_LIVE` DEV film; session revoke N/A vs later.  
3. US-028 reconciliation procedure after Auth/profile divergence.  
4. US-032 authorize temporary shared `role_permissions` revoke test or supply per-user grant revoke API.  
5. US-010 category + FORCE RLS.  
6. Push authorization (still not granted).  
7. Release 2 CADM-03 for US-040–042.

---

## 14. Recommended next closure wave (Wave B)

1. Owner D-02/D-04 → seed synthetic R08 → headed US-015/018/019/031/035.  
2. Optional live Auth ban/unban with `CAMPX_CADM02_AUTH_LIVE` on a disposable DEMO Auth user.  
3. Owner-approved US-032 live revoke runbook.  
4. US-026 last-admin / peer / other-college dedicated films.  
5. US-037 mega checklist or written acceptance of demo index.  
6. Do not start US-040–042 until CADM-03 exists.

---

## Commits

**No local commit created** in this wave (await owner `APPROVED … COMMIT` if desired).

**STOP for owner review.**
