# Brief — Public site & login

## 1. Screens & roles
| Screen | Route | Who sees it |
|---|---|---|
| Landing | `/` | Public |
| Login | `/login` | Public |
| Reset password | `/reset-password` | Recovery link holders |
| Access denied | `/access-denied` | Authenticated users blocked by role/scope |

## 2. State matrix (survive copy)
| State | Required copy / behaviour |
|---|---|
| normal | Landing story + Sign in; login form |
| loading | Login submit spinner (existing) |
| error | Auth error message region (existing wording) |
| DEMO | Landing: every number is a demonstration placeholder (existing landing notice) |
| access-denied | Access-denied page message for wrong desk |

## 3. Must not show
- Invented certifications (SOC-2, FERPA seals, NAAC/NIRF)
- Invented KPIs or fake campus photos
- Empty icon boxes for modules
- New CTAs not already in stories/landing

## 4. Must keep labels
- Landing demonstration-placeholder notice (verbatim from current landing)
- Text wordmark **CampXSync**

## 5. Selector contract
- `login-quick-student-documents`
- `login-quick-college-lifecycle`
- `login-quick-faculty-advisees`
- Preserve any `aria-label` / `aria-labelledby` on login dialogs (`demo-title` pattern on landing)

## 6. Data rule
All marketing sample values = DEMO placeholders only.

**Current-look:** `docs/trial/screenshots/login_redesign/`; Stitch public shell `e20cd6d813844c27bbd13583ac4d67ae`.
