# Regression report — CADM-02 PARTIAL consolidated closure

**Date:** 2026-12-02

| Suite | Command | Result |
|---|---|---|
| CADM-02 Maven | `mvn test -pl services/administration-services/cadm-02-user-management-service` | **Tests run: 69, Failures: 0, Errors: 0, Skipped: 0** — BUILD SUCCESS |
| Frontend typecheck | `cd frontend; npx tsc --noEmit` | **0 errors** |
| Stitch/persona headed | `node scripts/demo/cadm02_partial_closure_stitch_headed.mjs` | **8/8 PASS** |
| US-036 cleanup dry-run | `node scripts/dev/cadm02_cleanup_demo_invites.mjs` | exit 0; list status 200; demoDomain=3 |

No failed or skipped Maven tests. Headed failures: none.
