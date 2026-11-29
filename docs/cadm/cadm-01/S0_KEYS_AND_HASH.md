# CADM-01-US-005 — Additive permission keys (before/after hash proof)

**Story:** CADM-01 permission keys (additive, no widening) — **CADM-01-US-005**  
**Slice:** S0  
**Date:** 2026-11-29  
**DB:** Development only — CampXSync-Architecture-Dev (`azulbaxszsqxymqmlwfe`)

## Plain language

CADM-01 (College Profile & Configuration) needs its own permission keys so roles can view or manage college profile and settings. Adding keys must not change any existing non-CADM-01 key or grant. Holding a manage key still does **not** allow an edit until IADM (Institute Administration) confirms college-level delegation.

## Final key names

| Key | Meaning |
|---|---|
| `cadm01.profile.view` | View college profile fields |
| `cadm01.profile.manage` | Manage delegated profile fields (still needs IADM delegation) |
| `cadm01.config.view` | View effective college configuration |
| `cadm01.config.manage` | Manage delegated college settings (still needs IADM delegation) |
| `cadm01.history.view` | View configuration change history (DEFAULT: R04 College Admin only) |

## Role grants (templates)

| Role code | Role name | Keys |
|---|---|---|
| `COLLEGE_ADMIN` | R04 College Admin | all five keys |
| `PRINCIPAL` | R05 Principal | view only (`profile.view`, `config.view`) |
| `REGISTRAR` | R31 Registrar | view only |
| `INSTITUTION_ADMIN` | R03 Institution Admin | view only |
| `AUDITOR` / R28 | Auditor | **none** |

## Migration

- Forward: `database/migrations/20261129180000_cadm01_foundation_keys.sql`
- Rollback: `database/migrations/20261129180000_rollback__cadm01_foundation_keys.sql`
- Applied on DEV 2026-11-29 (additive `INSERT … WHERE NOT EXISTS` only)

## Before / after hashes (existing keys and grants unchanged)

Hashes cover **non-`cadm01.%`** rows only so the new keys do not change the comparison.

| Artefact | Before | After | Count | Result |
|---|---|---|---|---|
| `iam.permissions` (code not like `cadm01.%`) | `6147324a67217a50a750121786d8fe5c` | `6147324a67217a50a750121786d8fe5c` | 675 | **MATCH** |
| `iam.role_template_permissions` (permission_code not like `cadm01.%`) | `2cd6072f49b5e501598f88da02cbf149` | `2cd6072f49b5e501598f88da02cbf149` | 2242 | **MATCH** |
| `iam.role_permissions` joined to non-`cadm01.%` permissions | `f908b8c317c00a5b12cd7c03efc59389` | `f908b8c317c00a5b12cd7c03efc59389` | 284608 | **MATCH** |

## After inventory (new keys present)

DEV query: five rows `cadm01.config.manage`, `cadm01.config.view`, `cadm01.history.view`, `cadm01.profile.manage`, `cadm01.profile.view`.

## Evidence of “manage does not authorise alone”

Service default uses `UnavailableDelegationLookup` (contract pending). Every setting/field returns `LOOKUP_UNAVAILABLE` → UI state **Unavailable / delegation not confirmed**; saves return `CADM01_CONTRACT_PENDING`. See CADM-01-US-006 (Partial).

## Status

**API-ready** — keys applied, hashes match, matrix code in `Cadm01PermissionMatrix.java`.
