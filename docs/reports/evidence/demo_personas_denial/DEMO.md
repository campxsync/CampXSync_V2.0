# Demo personas denial headed proof

Date: 2026-12-05T10:29:34.590Z
Viewport: 1440x900
Result: 17 PASS / 2 FAIL (intentional Partial rows counted as FAIL)

| Story | Step | Result | Detail |
|---|---|---|---|
| CADM-05-US-025 | Dean (R07) denied on Campus Resources | PASS | http://localhost:3000/access-denied?reason=forbidden |
| CADM-05-US-025 | Facility Manager (R24) denied on Campus Resources | PASS | http://localhost:3000/access-denied?reason=forbidden |
| CADM-05-US-025 | Auditor (R28) denied on Campus Resources | PASS | http://localhost:3000/access-denied?reason=forbidden |
| CADM-05-US-025 | Department Staff (R34) denied on Campus Resources | PASS | http://localhost:3000/access-denied?reason=forbidden |
| CADM-05-US-025 | Academic Records Officer (R35) denied on Campus Resources | PASS | http://localhost:3000/access-denied?reason=forbidden |
| CADM-05-US-025 | Provisioning Operator (R38) denied on Campus Resources | PASS | http://localhost:3000/access-denied?reason=forbidden |
| CADM-05-US-025 | Faculty Advisor (R39) denied on Campus Resources | PASS | http://localhost:3000/access-denied?reason=forbidden |
| CADM-06-US-012 | System Admin (R02) denied on Reporting | PASS | http://localhost:3000/access-denied?reason=forbidden |
| CADM-06-US-012 | Dean (R07) denied on Reporting | PASS | http://localhost:3000/access-denied?reason=forbidden |
| CADM-06-US-012 | Facility Manager (R24) denied on Reporting | PASS | http://localhost:3000/access-denied?reason=forbidden |
| CADM-06-US-012 | Auditor (R28) denied on Reporting | PASS | http://localhost:3000/access-denied?reason=forbidden |
| CADM-06-US-012 | Department Staff (R34) denied on Reporting | PASS | http://localhost:3000/access-denied?reason=forbidden |
| CADM-06-US-012 | Academic Records Officer (R35) denied on Reporting | PASS | http://localhost:3000/access-denied?reason=forbidden |
| CADM-06-US-012 | Provisioning Operator (R38) denied on Reporting | PASS | http://localhost:3000/access-denied?reason=forbidden |
| CADM-06-US-012 | Faculty Advisor (R39) denied on Reporting | PASS | http://localhost:3000/access-denied?reason=forbidden |
| CADM-04-US-028/049 | Auditor (R28) denied on Directory | PASS | http://localhost:3000/access-denied?reason=forbidden |
| CADM-04-US-028/049 | Provisioning Operator (R38) denied on Directory | PASS | http://localhost:3000/access-denied?reason=forbidden |
| CADM-04-US-009 | Request-rate limits against scraping | FAIL | Carry-over Partial: prior headed 429 step requires CADM-04 live + allowlisted actor; persona seed alone does not close Academic assigned-classes gap |
| CADM-04-US-049 | Synthetic demo data pack | FAIL | Partial: no CADM-02 operator link-request queue; R38 denial above is only allowlist proof |
