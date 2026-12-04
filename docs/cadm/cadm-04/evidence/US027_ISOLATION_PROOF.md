# CADM-04 Cross-College & Cross-Tenant Isolation Proof (`CADM-04-US-027`)

**Date:** 2026-12-04  
**Target DB:** Development Supabase `azulbaxszsqxymqmlwfe`

## 1. Service-Level Isolation & Forged College ID Rejection
- `CollegeScopeGuardTest.rejectsForgedClientCollegeId`: verified that a client-supplied `collegeId` differing from the verified Gateway `X-College-Id` is rejected with `CADM04_SCOPE_VIOLATION` (`403`).
- `Cadm04ReadDesksTest.searchFiltersInactiveAndCrossCollegeAndStripsT3T4`: verified that student rows from `otherCollegeId` are filtered out and never returned.

## 2. Database-Level Isolation (`FORCE ROW LEVEL SECURITY`)
- Executed live against DEV `azulbaxszsqxymqmlwfe` under `SET LOCAL ROLE authenticated`:
  - Inserted a synthetic finding in `cadm04.directory_findings` for `tenantA` / `collegeA`.
  - Switched session claims (`request.jwt.claims`) to `tenantB` / `collegeB`.
  - `SELECT COUNT(*) FROM cadm04.directory_findings WHERE id = ?` returned **`0`**.
  - `UPDATE cadm04.directory_findings SET summary = 'TAMPERED' WHERE id = ?` affected **`0`** rows.
  - Transaction rolled back after verification (zero test residue left).
