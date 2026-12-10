# Project Branch Reconciliation (V2.2)

**Inspection date:** 2026-12-10 (V2.2 HRMS Wave Update)  
**Branch tip:** `feature/java-backend-integration` @ `17840b87`  
**LPR tip:** `d7c9cc3f19c624fefc8061a2dcafb4b1a28fb406`  
**No branch switch / commit / push / migration / production access**  


**Recommendation (not owner decision):** Treat `17840b87` on `feature/java-backend-integration` as ERP+docs working tip; keep LPR as landing SoR until merged. **OWNER DECISION REQUIRED** for integration.

**Deleted:** `cursor/project-handover-manual-14bd` after docs landed on JAVA (2026-12-08) — VERIFIED absent from remotes this session.


**Audit date:** 2026-12-07  
**Method:** `git fetch` + `rev-list` / `log` / `diff --stat` — no merge/rebase/checkout switch for content writing.

## 1. Branch tip matrix (VERIFIED this session)

| Branch | Tip SHA | Tip date | Tip subject (abbrev) | Ahead of main | Behind main | Ahead of JAVA | Behind JAVA |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `origin/main` | `9207066e60ff504999d65ecf142a16a3558ec69a` | 2026-10-11 | Merge PR #3 Dev1.0Branch | 0 | 0 | 2 | 446 |
| `origin/Dev1.0Branch` | `2eec86b253b2cb8d23d3dba0e3a730e26872b3b5` | 2026-10-11 | ADM-01 migrations + gateway FE | 0 | 2 | 0 | 446 |
| `origin/feature/java-backend-integration` | `17840b87` | 2026-12-07 | docs(cadm-08) registry sync | **446** | 2 | 0 | 0 |
| `origin/feature/landing-page-redesign` | `d7c9cc3f19c624fefc8061a2dcafb4b1a28fb406` | 2026-11-09 | Publish college-record home | 46 | 2 | 11 | **411** |
| `origin/cursor/project-handover-manual-14bd` | `a968e075b2fb16451da6574bf00e8db0bf546ae7` | 2026-12-07 | docs handover merge | 48 | 2 | 13 | 411 |
| `origin/ReviewBranch` | `a5b4de191bc8b7b776a30a298fc9546785c5ce9c` | 2026-11-09 | Remove unused dark dashboard | 35 | 2 | 7 | 418 |
| `origin/cursor/admin-rbac-matrix-9790` | `33281f0eae35d92ac74428ac03fc046edb577fb9` | 2026-11-20 | RBAC matrix v2 draft docs | 185 | 2 | 0 | 261 |
| `origin/backup/stm-02-*` | backup refs | 2026-11 | STM-02 backups | — | — | — | — |
| Other `cursor/*` home/logo | various | 2026-11 | public home experiments | — | — | — | — |

## 2. What each major line uniquely owns

### A. `feature/java-backend-integration` (primary product depth)

**Owns (VERIFIED present on tip):** IADM-01…08; CADM-01…06 & CADM-08; STM-01…06 runnable apps; ACD-01…10; Scripts_V3.0; ~112 incremental SQL migrations; MODULE_STATUS_REGISTRY; stitch packs; headed demos; 131 Next.js pages; Gateway routes through :8114; `scripts/dev/start_stack.ps1`.

**Does not own:** Latest public landing redesign (11 LPR-only commits); V1/V2 handover package living on the handover branch.

### B. `feature/landing-page-redesign`

**Owns:** Public/home college-record landing redesign and related frontend landing work.

**Missing vs JAVA:** Nearly all CADM/IADM/STM/ACD desk expansion and Scripts_V3.0.

### C. `cursor/project-handover-manual-14bd`

**Owns:** Parent handover documentation and V2 audit package. Based on LPR + handover commits. **Not** a runtime product branch.

### D. `main` / `Dev1.0Branch`

Early Oct 2026 ADM-01 era. **Stale** relative to JAVA (~446 commits behind).

### E. `cursor/admin-rbac-matrix-9790`

RBAC matrix documentation draft; later material appears on JAVA under `docs/architecture/Security/` (exact merge lineage not fully charted — **NOT VERIFIED** commit-by-commit).

## 3. Quantitative JAVA ↔ LPR delta (VERIFIED)

| Metric | Value |
| --- | --- |
| Commits JAVA not in LPR | 411 |
| Commits LPR not in JAVA | 11 |
| Files changed | ~5396 |
| `page.tsx` | JAVA **131** vs LPR **21** |

## 4. Authoritative implementation by component

| Component | Authoritative branch today | Confidence |
| --- | --- | --- |
| IADM / CADM / STM / ACD Java services | `feature/java-backend-integration` | VERIFIED |
| Bootstrap Scripts_V3.0 + incremental migrations | JAVA | VERIFIED |
| Expanded ERP Next.js desks | JAVA | VERIFIED |
| Latest public marketing/landing UX | `feature/landing-page-redesign` | VERIFIED |
| Handover documentation package | `cursor/project-handover-manual-14bd` | VERIFIED |
| Production cutover | None authorized — Wave 11 halted | DOCUMENTED |

## 5. Critical owner decision

**There is no single authoritative integrated branch** containing both full ERP desks and the latest landing redesign.

| Decision needed | Risk if deferred |
| --- | --- |
| Declare system-of-record / merge plan | Operators and audits continue describing different products |

**OWNER DECISION REQUIRED.**

## 6. Rules followed

Did not merge, rebase, cherry-pick, reset, or switch branches for deliverable writing. Inspected remotes via `git show` / `ls-tree` / `diff`.

---

## V2.2 Update — Branch Tip & HRMS Wave Commits (`feature/java-backend-integration`)

- **Current Tip:** `17840b87` on `feature/java-backend-integration` (pushed to `origin`).
- **Key HRMS Wave Commits:**
  - `3bb76ef3` / `09814d29` / `2d855726` / `b65af040` / `f6406d1c`: `HRM-01` (`:8115`)
  - `d4de1d33` / `ea6b22f5` / `c011b407` / `af60d1aa`: `HRM-02` (`:8116`)
  - `c62d1d8a` / `a27b0163` / `e7df449f` / `f236d4b4`: `HRM-03` (`:8117`)
  - `93cee85c` / `c602f5ef` / `9626a401`: `HRM-04` (`:8118`) + `PENDING_AND_BLOCKED_USER_STORIES.csv`
  - `17840b87`: Consolidated `HRM-02` / `HRM-03` artifact & platform commit
