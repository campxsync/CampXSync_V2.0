# CADM-03 Build & Run Defaults (DEV)

| Setting | Value |
|---|---|
| Module | `services/administration-services/cadm-03-roles-access-service` |
| Main class | `com.campx.cadm.access.Cadm03Application` |
| Port | **8109** |
| API prefix | `/api/v1/cadm/03` |
| Gateway route | `/api/v1/cadm/03` → `http://localhost:8109/api/v1/cadm/03` |
| Package | `com.campx.cadm.access` |
| PostgreSQL schema (read) | `cadm03` (tables may be absent in early scaffold — service returns empty lists) |
| JVM (stack script) | `-Xms32m -Xmx96m` |
| Audit prefix | `CADM03_*` via shared `audit.log_event` (fail-closed) |
| Permission keys | `cadm03.access.view`, `cadm03.request.submit`, `cadm03.request.approve`, `cadm03.assign.apply`, `cadm03.assign.revoke`, `cadm03.delegate.manage` |
| Allowlist env | `CAMPX_CADM03_ALLOWLIST` = **`R08,R09,R10,R11,R33,R34,R35,R36,R39`** (DEV stack default); intersected with `R04_PROHIBITED` in Java; DB mirror `cadm03.release_allowlist` |
| Shared IAM | `plat.cadm03_assign_role` / `plat.cadm03_revoke_role` — migration `20261202190000_cadm03_shared_iam_assign.sql` |
| IADM-03 V1.4 | **Never called** — ceiling encoded locally in `CeilingReader` |

## Build

```powershell
$env:PATH = "C:\Java\jdk\bin;" + $env:PATH
mvn -pl services/administration-services/cadm-03-roles-access-service -am test
mvn -pl services/administration-services/cadm-03-roles-access-service dependency:build-classpath `
  "-Dmdep.outputFile=classpath.txt" -q
```

## Health

```text
GET http://127.0.0.1:8109/api/v1/cadm/03/health
```

S2 mutations: `POST /requests`, `POST /requests/{id}/cancel|approve|reject|apply`, `POST /assignments/{id}/revoke`.