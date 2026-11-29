# CADM-01 interim close-out — CADM-01-US-035

**Story:** Close-out report with row-by-row status — **CADM-01-US-035**  
**Date:** 2026-11-29  
**Nature:** **Interim** — IADM college-delegation contract not ready; S2 saves HOLD

## Plain-language glossary

| Term | Meaning |
|---|---|
| CADM-01 | College Administration Module service 01 — College Profile & Configuration |
| IADM-02 | Platform Configuration & Policy (will own college-delegation contract) |
| R04 / R05 / R31 / R03 | College Admin / Principal / Registrar / Institution Admin |
| Partial | Built as far as allowed; blocker named |
| HOLD | Owner directed not to start until contract exists |

## Row-by-row status (honest)

| ID | Name | Status | Evidence |
|---|---|---|---|
| US-001 | Step 0 preflight | Report delivered | `STEP0_REPORT.md` |
| US-002 | Service scaffold | API-ready | `cadm-01-college-profile-service`, port 8107 |
| US-003 | Gateway + HMAC | API-ready | `GatewayConfig` route `/api/v1/cadm/01` |
| US-004 | RLS / least privilege | API-ready | `S0_RLS_PROOF.md` (FORCE RLS still open — needs DDL approval) |
| US-005 | Permission keys | API-ready | `S0_KEYS_AND_HASH.md`, commit `4108648` |
| US-006 | Delegation lookup | **Partial** | `S0_DELEGATION_LOOKUP.md` — UnavailableDelegationLookup only |
| US-007 | Effective config resolve | Partial | Read list from definitions; all states Unavailable until contract |
| US-008 | Shared audit | API-ready | `DurableAuditWriter`, `S0_AUDIT_AND_VERSION.md` |
| US-009 | Version check | API-ready | `VersionCheckTest` |
| US-010 | Active college context | Screen-ready / demo pending stack | UI overview |
| US-011 | R03 college selector | Screen-ready | UI + `/colleges` |
| US-012 | Overview S01 | Screen-ready | `/college/profile` |
| US-013 | Profile read S02 | Screen-ready | profile section |
| US-014 | Effective config S03 | Screen-ready | table + states |
| US-015 | Inspect inherited/locked | Screen-ready | setting detail pane (reason + contact institute admin) |
| US-016 | Why no edit | Screen-ready | reason column; no edit control |
| US-017 | Read-only R05/R31/R03 | Screen-ready | posture labels; writes refused |
| US-018 | Edit delegated profile | **HOLD** | Owner: contract pending |
| US-019 | (if present in CSV) | see CSV | — |
| US-020 | Change delegated setting | **HOLD** | Owner |
| US-021 | Save-time re-check | **HOLD** | Owner |
| US-022 | Direct edit refuse | Partial | Save path refuses; full journey with live delegation HOLD |
| US-023–024 | (CSV) | see backlog | — |
| US-025 | History read | Partial | CADM-01 `/history` from `audit.events`; IADM-08 search path for platform ops |
| US-026 | Before/after policy | DEFAULT item+outcome only | DurableAuditWriter |
| US-027 | History not for others | API-ready | `HistoryRbacTest` |
| US-028 | Loading/empty/failure states | Screen-ready | fault switch + states on page |
| US-029 | (CSV) | see backlog | — |
| US-030 | Safe errors | API-ready | `SafeErrorMessageTest` + controller safe messages |
| US-031 | Security persona pack | Partial | `S4_PERSONA_MATRIX.md` |
| US-032 | DEMO data via owning authority | **HOLD** | Owner |
| US-033 | Full Panel 15 headed film | Not done | Needs S2 + R05 Auth; S1 partial film when stack up |
| US-034 | Legacy reconciliation | Report delivered | `S4_LEGACY_RECONCILIATION.md` |
| US-035 | Close-out | This interim report | — |

## Open items

1. IADM-02 college-delegation contract (blocks S2 US-018/020/021/032 and save demos).
2. `core.colleges` FORCE RLS = false — DDL approval needed.
3. R05 Principal: profile in DEV but **no** `auth.users` row — cannot headed-login.
4. R03 / R05 not in `.env.audit` — entries requested from owner (see session report).

## Commits

Local only; nothing pushed. See `git log` for `feat(cadm-01): …` messages.
