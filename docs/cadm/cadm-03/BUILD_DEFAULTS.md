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
| Allowlist env | `CAMPX_CADM03_ALLOWLIST` — default **empty**; intersected with local `R04_PROHIBITED` ceiling |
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

Mutations (`POST`/`PUT`/`PATCH`/`DELETE`) return **501** until shared-IAM apply lands.