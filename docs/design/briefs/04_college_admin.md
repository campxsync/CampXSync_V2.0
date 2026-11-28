# Brief — College Admin (R04) & Registrar (R31)

## 1. Screens & roles
College Admin (R04): full `/college/*` nav. Registrar (R31): lifecycle, enrollment, account-provisioning, documents, guardians only.

Special: `/college/security` — summary only (IADM-07); **no finding details**.

## 2. State matrix
Preserve empty/loading/error/access-denied on STM desks and IADM college security/governance pages. DEMO ONLY strings on governance/security where already present.

## 3. Must not show
- Finding details for College Admin (R04) on security
- Export controls where CSV says none
- Platform configuration desks

## 4. Must keep labels
IADM-07 / IADM-05 college DEMO and denial copy; STM verification labels.

## 5. Selector contract
All `data-testid` under `college/**` (≈108) — films under `docs/demos/STM-*` and IADM-07 `R04_college.png`.

## 6. Data rule
No invented compliance seals.
