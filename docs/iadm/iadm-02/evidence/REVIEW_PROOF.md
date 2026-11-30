# IADM-02 delegation review proof

Pass 13/13

```json
{
  "story": "IADM-02-delegation-review-proof",
  "unitTestsIadm02": {
    "total": 20,
    "suites": {
      "CollegeDelegationRulesTest": 6,
      "ConfigPermissionMatrixTest": 7,
      "ConfigValidationTest": 4,
      "PlatformConfigScaffoldTest": 3
    }
  },
  "results": [
    {
      "name": "locked_refuse_security.session_timeout_min",
      "ok": true,
      "detail": {
        "status": 403,
        "errorCode": "IADM02_DELEGATION_LOCKED",
        "detail": "This setting is locked by IADM policy and can never be delegated."
      }
    },
    {
      "name": "locked_refuse_iam.delegation.max_validity_days",
      "ok": true,
      "detail": {
        "status": 403,
        "errorCode": "IADM02_DELEGATION_LOCKED",
        "detail": "This setting is locked by IADM policy and can never be delegated."
      }
    },
    {
      "name": "locked_refuse_billing.timezone",
      "ok": true,
      "detail": {
        "status": 403,
        "errorCode": "IADM02_DELEGATION_LOCKED",
        "detail": "This setting is locked by IADM policy and can never be delegated."
      }
    },
    {
      "name": "locked_refuse_billing.grace.days",
      "ok": true,
      "detail": {
        "status": 403,
        "errorCode": "IADM02_DELEGATION_LOCKED",
        "detail": "This setting is locked by IADM policy and can never be delegated."
      }
    },
    {
      "name": "r03_grant_cross_institute_denied",
      "ok": true,
      "detail": {
        "status": 404,
        "errorCode": "IADM02_RESOURCE_NOT_FOUND",
        "detail": "College was not found."
      }
    },
    {
      "name": "r01_seed_demo_email_for_revoke",
      "ok": true,
      "detail": {
        "status": 409
      }
    },
    {
      "name": "r03_list_no_cross_institute_rows",
      "ok": true,
      "detail": {
        "status": 200,
        "itemCount": 0,
        "leakedCount": 0
      }
    },
    {
      "name": "r03_revoke_cross_institute_denied",
      "ok": true,
      "detail": {
        "status": 404,
        "errorCode": "IADM02_RESOURCE_NOT_FOUND",
        "detail": "Delegation was not found."
      }
    },
    {
      "name": "effective_config_client_spoof_headers_refused",
      "ok": true,
      "detail": {
        "status": 503,
        "errorCode": "IADM02_LOOKUP_UNAVAILABLE",
        "detail": "Verified institute and college identity are required."
      }
    },
    {
      "name": "lookup_client_spoof_query_and_headers_unavailable",
      "ok": true,
      "detail": {
        "status": 200,
        "outcome": "LOOKUP_UNAVAILABLE",
        "reason": "Verified institute and college identity are required"
      }
    },
    {
      "name": "r03_effective_config_no_demo_cross_institute",
      "ok": true,
      "detail": {
        "status": 200,
        "tenantId": "a0000000-0000-0000-0000-000000000001",
        "collegeId": "a0000000-0000-0000-0000-000000000002",
        "demoLeak": false
      }
    },
    {
      "name": "r01_list_demo_college_ok",
      "ok": true,
      "detail": {
        "status": 200,
        "itemCount": 3
      }
    },
    {
      "name": "cadm_stub_class_deny_default",
      "ok": true,
      "detail": {
        "class": "UnavailableDelegationLookup",
        "behaviour": "Always LOOKUP_UNAVAILABLE; permitsEdit()=false; contractPending=true",
        "unitEvidence": "services/.../cadm-01/.../DelegationLookupTest.productionDefaultAlwaysUnavailable"
      }
    }
  ],
  "pass": 13,
  "total": 13
}
```
