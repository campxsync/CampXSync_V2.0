# CADM-01-US-031 — Security and persona test pack (read paths)

**Story:** Security and persona test pack — **CADM-01-US-031**  
**Status:** **Partial** — read paths + unit matrix + DB cross-tenant refuse; S2 edit cells HOLD; R05 headed login blocked (no Auth user)

## Plain language

Prove each role can or cannot view profile, configuration, history, and (later) edit. Also prove cross-college refusal and that unsigned gateway calls are refused.

## Persona matrix (expected vs actual — read / refuse)

| Persona | View profile | View config | View history | Edit profile | Edit setting |
|---|---|---|---|---|---|
| R04 College Admin | allow / matrix+API | allow / matrix+API | allow / matrix | refuse (contract pending) / `CADM01_CONTRACT_PENDING` | refuse / same |
| R05 Principal | allow / matrix | allow / matrix | refuse / US-027 | refuse | refuse |
| R31 Registrar | allow / matrix | allow / matrix | refuse | refuse | refuse |
| R03 Institution Admin | allow / matrix + selector | allow | refuse | refuse | refuse |
| R28 Auditor | refuse / no keys | refuse | refuse | refuse | refuse |
| Student (unrelated) | refuse | refuse | refuse | refuse | refuse |

Evidence: `Cadm01PermissionMatrixTest`, `HistoryRbacTest`, save refuse in `Cadm01Controller` / `refuseSave`.

## Cross-college / signature

| Check | Result | Evidence |
|---|---|---|
| Cross-tenant DB write as authenticated | 0 rows | `S0_RLS_PROOF.md` |
| Client-supplied foreign college ID (bound roles) | `CADM01_SCOPE_DENIED` | DomainService.resolveScope |
| Call without gateway HMAC | 401 from GatewayHmacVerifier | same pattern as IADM services |
| Existing non-cadm01 grant hash | unchanged | `S0_KEYS_AND_HASH.md` |

## Persona availability

| Persona | `.env.audit` | Auth login | Notes |
|---|---|---|---|
| R04 | `COLLEGE_ADMIN_EMAIL` | yes | Use for headed demo |
| R31 | `REGISTRAR_PILOT_EMAIL` | yes | Use for headed demo |
| R03 | **missing** | seed R03 exists under IADM local seed (not `.env.audit`) | Add entry below; headed may use seed file |
| R05 | **missing** | **auth.users row NOT FOUND** for `principal.demo@campxsync.test` | Cannot headed-login until Auth user created |
