# Project Security and RBAC Audit

**Audit date:** 2026-12-07  
**Code tip primarily inspected:** `origin/feature/java-backend-integration` @ `b7822ca19ccaaafce322b71c1270f1bba1878ebb`  
**Secrets printed:** none  
**Live penetration / RLS suite this session:** NOT RUN → tenant isolation claims remain cautious

## 1. Authentication

| Topic | Finding | Class |
| --- | --- | --- |
| Supabase Auth email/password | Login/reset pages present | VERIFIED routes |
| Session cookies via `@supabase/ssr` | Middleware pattern | VERIFIED on JAVA middleware |
| PKCE `/auth/callback` | Present in FE trees historically | VERIFIED pattern (confirm on tip as needed) |
| Test session cookie | Disabled in production env | VERIFIED pattern on LPR-era `test-session-gate`; confirm JAVA |
| JWT → Gateway | Claims forwarded; client identity headers untrusted | DOCUMENTED AGENTS.md |
| Custom access token hook | `85_auth_hook.sql` + README | DOCUMENTED; live enablement NOT VERIFIED |

## 2. Authorization / RBAC

| Topic | Finding | Class |
| --- | --- | --- |
| Canonical matrices | `docs/architecture/Security/CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md` (+ docx combined) | DOCUMENTED on JAVA |
| Roles in UI nav | R01-like platform_admin through student; registrar=R31; principal=R05; hod=R08 | VERIFIED nav-config |
| R31 Registrar | Nav desks; CADM-08 non-prod allowlist excludes R31 | VERIFIED + DOCUMENTED owner decision |
| Permission keys | Large `iam.permissions` catalogue; additive `cadm05.*`/`cadm06.*`/`cadm08.*`/`cadm07.*` (intended) | REPORTED hashes in Step0 proofs |
| Edge allowlists | `CAMPX_CADM0x_ALLOWLIST` empty-deny pattern | VERIFIED middleware snippets |
| resolve-role | Server SQL against plat/iam/core | VERIFIED residual `@/lib/db` consumer |
| Separation of duties | Encoded in Scripts_V3.0 workflow rules | DOCUMENTED README |

## 3. Gateway trust boundary

| Control | Status |
| --- | --- |
| Single ingress :8080 | VERIFIED |
| HMAC gateway signatures | DOCUMENTED required |
| Rate limiting (desk + data-movement) | REPORTED DEV verify for data-movement groups |
| Fail-closed missing context | Pattern in CADM services REPORTED |

## 4. Database privileges & RLS

| Topic | Finding |
| --- | --- |
| Scripts_V3.0 `60_rls.sql` | Large RLS pack VERIFIED as file |
| FORCE RLS proofs | Module Step0 reports for CADM-05/06/08 REPORTED |
| `campx_app_server` NOBYPASSRLS | Wave G1 REPORTED historically on DEV |
| Table-owner bypass risk | Historical CRITICAL on owner connections; residual FE SQL increases risk if privileged role used | CONFLICTING historical claims vs remediation — **live state NOT VERIFIED** |
| Production DB guard | Fail-fast on production ref in FE db helper (LPR/parent) | VERIFIED pattern |

## 5. Tenant / college isolation

| Topic | Finding |
| --- | --- |
| Architecture rule | Tenant from verified token only | DOCUMENTED |
| Cross-tenant penetration suite | Explicitly **not yet run** per AGENTS.md phrasing | DOCUMENTED |
| College scope guards | CollegeScopeGuard pattern in CADM services | REPORTED tests |

## 6. Secrets & configuration

| Topic | Guidance |
| --- | --- |
| Retrieval | `.env.audit` / vault — **names only** in docs |
| Never commit | Passwords, JWTs, service keys, DATABASE_URL with secrets |
| Rotation | OWNER DECISION REQUIRED for cadence |
| Connector secrets (CADM-08) | Secret facility **BLOCKED** / owner pending |

## 7. Audit logging & evidence

| Topic | Finding |
| --- | --- |
| Shared `audit.log_event` | Used by IADM/CADM modules REPORTED |
| Append-only intent | CADM-07 stories require no mutation of audit events | DOCUMENTED intent; CADM-07 unimplemented |
| Evidence storage | CC-03 HELD; document service exists for STM docs | PARTIAL |
| Export controls | CADM-06/08 deny until IADM-05 policy | REPORTED / BLOCKED |

## 8. File upload / malware

| Topic | Finding |
| --- | --- |
| STM documents | Controlled/non-live malware adapter per owner defaults 2026-12-05 | DOCUMENTED do-not-build live AV |
| CADM-08 file types | Scanner carry-over | DOCUMENTED |

## 9. Explicit security risks / open decisions

| ID | Risk / decision | Priority |
| --- | --- | --- |
| S-01 | Residual `@/lib/db` paths bypass Gateway (faculty, some student, resolve-role, attendance report) | HIGH |
| S-02 | Cross-tenant penetration suite not run | HIGH before prod |
| S-03 | CADM-07 registry overclaim + broken nav | MEDIUM (integrity) |
| S-04 | Prod historySave / export / connector secrets undecided | HIGH before prod |
| S-05 | Wave 11 production cutover halted — correct until auth | INFO |
| S-06 | Test personas missing for full denial matrices | MEDIUM |
| S-07 | Privileged DB roles for any residual SQL | CRITICAL if pointed at non-DEV |

## 10. Production safety checklist (documentation)

- [ ] DEV ref only  
- [ ] No production migrations  
- [ ] Empty CADM allowlists in prod  
- [ ] HistorySave false  
- [ ] REAL_FLOWS false unless approved  
- [ ] Least-privilege DB role  
- [ ] Gateway HMAC secrets rotated and not logged  
