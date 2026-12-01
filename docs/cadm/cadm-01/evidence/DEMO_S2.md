# CADM-01 S2 headed demo (US-033 Panel 15 + E7)

Date: 2026-12-01T09:34:18.223Z
College: a0000000-0000-0000-0000-000000000002
Result: 15 PASS / 0 FAIL

| Step | OK | Detail |
|---|---|---|
| discover-r04-college | PASS | a0000000-0000-0000-0000-000000000002 |
| US-032 grant website via IADM-02 | PASS | status=409 id=15f2c14e-a56f-4836-9f40-3c65800cb8cc |
| US-018 website editable after grant | PASS | input visible |
| US-018/024 successful save + S06 saved | PASS | https://demo-cadm01-1796117600340.campxsync.edu |
| US-018/022 email not editable without delegation | PASS | wrap=true input=false |
| US-023 stale-version conflict panel | PASS | S06 conflict |
| US-029 audit unavailable — no success | PASS | S06 technical |
| US-021 revoke via IADM-02 | PASS | status=200 |
| US-021 editable cleared after revoke | PASS | input removed on reload |
| re-grant website after revoke film | PASS | status=201 |
| wrong-college / no-access denial | PASS | panel visible |
| US-025 history visible for R04 | PASS |  |
| R05 View only / no edit | PASS | Principal — View only |
| R31 View only / no edit | PASS | Registrar — View only |
| R03 View only / no edit | PASS | Institution Admin — View only |

Videos: Playwright recordings under this evidence folder.
Delegations: IADM-02 grant/revoke only (no CADM-01 delegation writes).