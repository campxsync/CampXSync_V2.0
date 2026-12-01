# CADM-02 Panel 8 state pack (US-003)

**Label:** States listed as DERIVED are built from Stitch S01–S05 loaded screens + CADM-01 sibling banner patterns. They are **DERIVED — NOT STITCH-GENERATED**.

| State | Applies to | Delivery | Exact / required copy |
|---|---|---|---|
| loading | S01–S05 | DERIVED — skeleton overlay (`states/loading.html`) | — |
| loaded | S01–S05 | Stitch base screens | — |
| read-only | S01–S05 | DERIVED — muted actions (`states/read_only.html`) | Actions unavailable in read-only mode |
| limited scope | S01–S05 | DERIVED (`states/limited_scope.html`) | You can only manage users in your authorised categories |
| handover absent | S01–S05 | DERIVED (`states/handover_absent.html`) | College handover is not complete for this institution |
| wrong college | S01–S05 | DERIVED (`states/wrong_college.html`) | This account is outside your college scope |
| revoked authority | S01–S05 | DERIVED (`states/revoked_authority.html`) | Your authority for this action was withdrawn |
| conflict | S04–S05 | Covered by S07 conflict result | Refresh and retry |
| validation error | S04–S05 | Covered by S07 validation result | Field-level hints |
| action in progress | S04–S05 | DERIVED (`states/action_in_progress.html`) | Working… |

**R03:** No CADM-02 desk in any state (nav omits User Administration for Institution Admin after handover).

**College context:** Every base Stitch screen and every DERIVED state keeps the active college chip visible.
