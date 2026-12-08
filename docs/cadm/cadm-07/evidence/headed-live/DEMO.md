# CADM-07 Live Headed Demo

- Pass: 19
- Fail: 0

| Step | Result | Detail |
|---|---|---|
| R05 Principal history excluded | PASS | Permission denied for Audit & Compliance action. |
| R04 desk reachable | PASS | http://localhost:3000/college/audit-compliance |
| US-032 published checklist live | PASS | SEC-CTRL-001 — MFA for privileged accountsv1 · PUBLISHED · MANDATORY · Access Hygiene |
| US-031 audit search live response | PASS | Loaded 25 college-scoped audit event(s). |
| US-028 history live | PASS | [] |
| US-033 evidence submit live | PASS | {"submissionId":"507513e9-5306-49ae-99d7-73e127dfdf69","submissionRef":"EVD-D63FF15F","documentId":"2626d0fb-e202-4535-95ac-78369150373f","status":"SUBMITTED","collegeId":"a0000000-0000-0000-0000-000000000002","httpSuccess":true} |
| US-034 self-review SoD denied | PASS | CADM07_SOD_VIOLATION: Separation of duties violated for this evidence action. |
| US-034 authority grant | PASS | {"grantId":"a3a5709a-ad99-44fa-8c41-38755afe02a9","purpose":"EVIDENCE_APPROVER","httpSuccess":true} |
| R10 faculty desk for review | PASS | http://localhost:3000/college/audit-compliance |
| US-034 assigned reviewer accepted | PASS | {"submissionId":"507513e9-5306-49ae-99d7-73e127dfdf69","decision":"ACCEPTED","status":"IN_REVIEW","httpSuccess":true} |
| US-034 assigned approval | PASS | {"submissionId":"507513e9-5306-49ae-99d7-73e127dfdf69","status":"ACCEPTED","httpSuccess":true} |
| US-035 remediation create | PASS | {"remediationId":"452d7ba9-8bb8-4cb5-b78c-544a53025f52","remediationRef":"REM-54F5B495","status":"OPEN","httpSuccess":true} |
| US-036 investigation note | PASS | {"noteId":"4476a39b-c31b-4308-bc29-8e0bfd8c8dff","noteRef":"NOTE-C92DEA85","status":"OPEN","httpSuccess":true} |
| US-037 individual download | PASS | {"documentId":"2626d0fb-e202-4535-95ac-78369150373f","storageBucket":"student-documents","storagePath":"tenants/a0000000-0000-0000-0000-000000000001/students/70a8ffae-b5ad-4c61-a401-16f220893df4/2626d0fb-e202-4535-95ac-78369150373f/v1-evidence.pdf","mimeType":"application/pdf","sizeBytes":67,"token":"MjYyNmQwZmItZTIwMi00NTM1LTk1YWMtNzgzNjkxNTAzNzNmfGEwMDAwMDAwLTAwMDAtMDAwMC0wMDAwLTAwMDAwMDAwMDAwMXw3MGE4ZmZhZS1iNWFkLTRjNjEtYTQwMS0xNmYyMjA4OTNkZjR8MTc5NjYzODk5NA.9037c01655c76107a7866ffc146e18b3444 |
| US-037 ZIP export live | PASS | {"token":"MjYyNmQwZmItZTIwMi00NTM1LTk1YWMtNzgzNjkxNTAzNzNmfGEwMDAwMDAwLTAwMDAtMDAwMC0wMDAwLTAwMDAwMDAwMDAwMXw3MGE4ZmZhZS1iNWFkLTRjNjEtYTQwMS0xNmYyMjA4OTNkZjR8MTc5NjYzODk5Ng.15e7127c44471968b8c344f27d20110e7168a7fb3c1fd9aa9bcc05f61faf18c9","expiresAt":"2026-12-07T10:23:16Z","downloadPath":"/api/v1/documents/cadm07/export-zip/download?token=MjYyNmQwZmItZTIwMi00NTM1LTk1YWMtNzgzNjkxNTAzNzNmfGEwMDAwMDAwLTAwMDAtMDAwMC0wMDAwLTAwMDAwMDAwMDAwMXw3MGE4ZmZhZS1iNWFkLTRjNjEtYTQwMS0xNmYyMjA4OTNkZjR8MTc5NjYzODk |
| Append-only denial | PASS | Shared audit events are append-only and cannot be mutated by CADM-07. |
| R31 registrar desk | PASS | http://localhost:3000/college/audit-compliance |
| R08 HOD desk | PASS | http://localhost:3000/college/audit-compliance |
| R08 HOD ZIP scope gate | PASS | CADM07_FORBIDDEN: Permission denied for Audit & Compliance action. |
