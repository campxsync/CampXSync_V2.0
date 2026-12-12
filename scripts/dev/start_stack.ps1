# scripts/dev/start_stack.ps1
$ErrorActionPreference = "Stop"

$baseDir = "D:\CampXSync\CampXSync_V2.0"
$logDir = "$baseDir\docs\latency-audit\logs"
if (-not (Test-Path $logDir)) {
    New-Item -ItemType Directory -Path $logDir -Force | Out-Null
}

# Load DEV secrets into process env (never print values). Required for STM-06 object storage etc.
function Import-CampxEnvFile {
    param([string]$Path)
    if (-not (Test-Path $Path)) { return 0 }
    $loaded = 0
    foreach ($line in Get-Content $Path) {
        if ($line -match '^\s*#' -or $line -notmatch '=') { continue }
        $parts = $line.Split('=', 2)
        if ($parts.Count -lt 2) { continue }
        $name = $parts[0].Trim()
        if ([string]::IsNullOrWhiteSpace($name)) { continue }
        $val = $parts[1].Trim()
        if (($val.StartsWith('"') -and $val.EndsWith('"')) -or ($val.StartsWith("'") -and $val.EndsWith("'"))) {
            $val = $val.Substring(1, $val.Length - 2)
        }
        if (-not [string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($name))) { continue }
        [Environment]::SetEnvironmentVariable($name, $val, 'Process')
        $loaded++
    }
    return $loaded
}
$envLoaded = 0
$envLoaded += [int](Import-CampxEnvFile "$baseDir\.env.audit")
$envLoaded += [int](Import-CampxEnvFile "$baseDir\frontend\.env.local")
Write-Host "Loaded $envLoaded DEV env keys into process (values not logged)." -ForegroundColor DarkGray
if (-not $env:CAMPX_CADM07_ALLOWLIST) {
    $env:CAMPX_CADM07_ALLOWLIST = "R04,R05,R08,R10,R31"
}
if (-not $env:CAMPX_CADM07_TEST_FIXTURE) {
    $env:CAMPX_CADM07_TEST_FIXTURE = "false"
}
# CADM-08 owner decisions (2026-12-07): non-prod allowlist R04+R05 only; history save ON in DEV.
# Service/production defaults remain empty allowlist and historySave=false when these envs are unset outside start_stack.
if (-not $env:CAMPX_CADM08_ALLOWLIST) {
    $env:CAMPX_CADM08_ALLOWLIST = "R04,R05"
}
# CADM-09 non-prod allowlist (R05 Principal writer/publisher, R04 College Admin view-only, R10 Faculty neutral notice).
# Service/production code default remains empty allowlist (deny all).
if (-not $env:CAMPX_CADM09_ALLOWLIST) {
    $env:CAMPX_CADM09_ALLOWLIST = "R04,R05,R10,COLLEGE_ADMIN,PRINCIPAL,FACULTY"
}
if (-not $env:CAMPX_CADM09_ALLOWLIST_ENFORCED) {
    $env:CAMPX_CADM09_ALLOWLIST_ENFORCED = "true"
}
# HRM-01 non-prod allowlist (code default in middleware.ts stays empty = deny all).
if (-not $env:CAMPX_HRM01_ALLOWLIST) {
    $env:CAMPX_HRM01_ALLOWLIST = "R17,R18,R05,R08,R04,R28,HR_MANAGER,HR_OFFICER,PRINCIPAL,HOD,COLLEGE_ADMIN,AUDITOR"
}
# HRM-02 non-prod allowlist (code default in middleware.ts stays empty = deny all).
if (-not $env:CAMPX_HRM02_ALLOWLIST) {
    $env:CAMPX_HRM02_ALLOWLIST = "R17,R18,R05,R08,R04,R10,R28,HR_MANAGER,HR_OFFICER,PRINCIPAL,HOD,COLLEGE_ADMIN,FACULTY,AUDITOR"
}
# HRM-03 non-prod allowlist (code default in middleware.ts stays empty = deny all).
if (-not $env:CAMPX_HRM03_ALLOWLIST) {
    $env:CAMPX_HRM03_ALLOWLIST = "R17,R18,R05,R08,R04,R10,R07,R09,R31,R28,HR_MANAGER,HR_OFFICER,PRINCIPAL,HOD,COLLEGE_ADMIN,FACULTY,DEAN,PROGRAM_COORDINATOR,REGISTRAR,AUDITOR"
}
# HRM-04 non-prod allowlist (code default in middleware.ts stays empty = deny all; R04 excluded per D-RBAC-M12).
if (-not $env:CAMPX_HRM04_ALLOWLIST) {
    $env:CAMPX_HRM04_ALLOWLIST = "R17,R18,R05,R08,R10,R07,R09,R31,R28,HR_MANAGER,HR_OFFICER,PRINCIPAL,HOD,FACULTY,DEAN,PROGRAM_COORDINATOR,REGISTRAR,AUDITOR"
}
# HRM-05 non-prod allowlist (code default in middleware.ts stays empty = deny all; R04/R08 own-record /my/compensation ONLY per HRM05-OD-09).
if (-not $env:CAMPX_HRM05_ALLOWLIST) {
    $env:CAMPX_HRM05_ALLOWLIST = "R17,R18,R05,R04,R08,R10,R07,R09,R31,R15,R16,R28,HR_MANAGER,HR_OFFICER,PRINCIPAL,COLLEGE_ADMIN,HOD,FACULTY,DEAN,PROGRAM_COORDINATOR,REGISTRAR,FINANCE_MANAGER,ACCOUNTANT,AUDITOR"
}
# HRM-06 non-prod allowlist (code default in middleware.ts stays empty = deny all; R04 read-only R2 readiness ONLY per OD-07).
if (-not $env:CAMPX_HRM06_ALLOWLIST) {
    $env:CAMPX_HRM06_ALLOWLIST = "R17,R18,R05,R06,R31,R08,R10,R04,R28,R21,R24,R38,HR_MANAGER,HR_OFFICER,PRINCIPAL,VICE_PRINCIPAL,REGISTRAR,HOD,FACULTY,COLLEGE_ADMIN,AUDITOR,LIBRARIAN,FACILITY_MANAGER,IAM_OPERATOR"
}
if (-not $env:CAMPX_CADM08_TEST_FIXTURE) {
    $env:CAMPX_CADM08_TEST_FIXTURE = "true"
}
if (-not $env:CAMPX_CADM08_HISTORY_SAVE) {
    $env:CAMPX_CADM08_HISTORY_SAVE = "true"
}
if (-not $env:CAMPX_CADM08_REAL_FLOWS) {
    # Prompt 7: non-prod only — Gateway data-movement limiter verified (see GATEWAY_RATE_LIMITER_REPORT.md).
    # Production / service code default stays false.
    $env:CAMPX_CADM08_REAL_FLOWS = "true"
}

Write-Host "=================================================" -ForegroundColor Cyan
Write-Host "       Starting CampXSync Core Service Stack     " -ForegroundColor Cyan
Write-Host "=================================================" -ForegroundColor Cyan

# 1. Free RAM Check
try {
    $os = Get-CimInstance Win32_OperatingSystem -ErrorAction Stop
    $freeRamGb = [math]::Round($os.FreePhysicalMemory / 1048576, 2)
    Write-Host "System Check: Available RAM = $freeRamGb GB" -ForegroundColor White
    if ($freeRamGb -lt 3.0) {
        Write-Host "WARNING: Free RAM ($freeRamGb GB) is below 3.0 GB threshold." -ForegroundColor Yellow
        Write-Host "Cleaning up existing microservice listeners to free memory..." -ForegroundColor Yellow
        & "$baseDir\scripts\dev\stop_stack.ps1"
        Start-Sleep -Seconds 2
        $osAfter = Get-CimInstance Win32_OperatingSystem -ErrorAction Stop
        $freeRamGbAfter = [math]::Round($osAfter.FreePhysicalMemory / 1048576, 2)
        Write-Host "Available RAM after cleanup: $freeRamGbAfter GB" -ForegroundColor White
        if ($freeRamGbAfter -lt 3.0) {
            Write-Host "CRITICAL: Free RAM ($freeRamGbAfter GB) is still below 3.0 GB. Please close high-memory applications." -ForegroundColor Red
        }
    }
}
catch {
    Write-Host "System Check: Free RAM detection unavailable, proceeding..." -ForegroundColor DarkGray
}

# 2. Stop old listeners on core + academic ports
# Wave D G-RAM-01: include Curriculum 8084, Calendar 8089, Learning Resources 8090, Assessment 8091
$targetPorts = @(8080, 8081, 8093, 8098, 8096, 8083, 8084, 8085, 8086, 8087, 8088, 8089, 8090, 8091, 8092, 8099, 8100, 8101, 8102, 8103, 8104, 8105, 8106, 8107, 8108, 8109, 8110, 8111, 8112, 8113, 8114, 8115, 8116, 8117, 8118, 8119, 8120, 3000)
foreach ($p in $targetPorts) {
    $conns = Get-NetTCPConnection -LocalPort $p -ErrorAction SilentlyContinue
    if ($conns) {
        $pids = $conns | Select-Object -ExpandProperty OwningProcess -Unique
        foreach ($procId in $pids) {
            Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue
        }
    }
}
Start-Sleep -Seconds 1

# 3. Launch Student Documents Service (STM-06) on port 8098
Write-Host "Starting STM-06 Student Documents Service on port 8098 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$docDir = "$baseDir\services\student-services\document-service"
$docCp = (Get-Content "$docDir\classpath.txt" -Raw).Trim()

$docProc = Start-Process -FilePath "java" -ArgumentList @(
    "-Xms32m",
    "-Xmx96m",
    "-Dcampx.persistence.mode=postgres",
    "-Dcampx.internal.auth.enabled=true",
    "-cp",
    "target\classes;$docCp",
    "com.campx.document.DocumentApplication",
    "8098"
) -WorkingDirectory $docDir -RedirectStandardOutput "$logDir\stm-06.log" -RedirectStandardError "$logDir\stm-06.err" -WindowStyle Minimized -PassThru

Write-Host "STM-06 launched with PID $($docProc.Id)" -ForegroundColor DarkGray

# 3a. Launch Institute Admin Service (ADM-01 / IAM Path C) on port 8081
Write-Host "Starting ADM-01 Institute Admin Service on port 8081 (-Xms32m -Xmx128m)..." -ForegroundColor Cyan
$iamDir = "$baseDir\services\administration-services\institute-admin-service"
$iamCp = (Get-Content "$iamDir\classpath.txt" -Raw).Trim()

$iamProc = Start-Process -FilePath "java" -ArgumentList @(
    "-Xms32m",
    "-Xmx128m",
    "-Dcampx.persistence.mode=postgres",
    "-Dcampx.internal.auth.enabled=true",
    "-cp",
    "target\classes;$iamCp",
    "com.campx.admin.institute.InstituteAdminApplication",
    "8081"
) -WorkingDirectory $iamDir -RedirectStandardOutput "$logDir\adm-01.log" -RedirectStandardError "$logDir\adm-01.err" -WindowStyle Minimized -PassThru

Write-Host "ADM-01 launched with PID $($iamProc.Id)" -ForegroundColor DarkGray

# 3a1. Launch IADM-01 Institute & Tenant Lifecycle on port 8099
Write-Host "Starting IADM-01 Tenant Lifecycle Service on port 8099 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$iadm01Dir = "$baseDir\services\administration-services\iadm-01-tenant-lifecycle-service"
if (Test-Path "$iadm01Dir\classpath.txt") {
    $iadm01Cp = (Get-Content "$iadm01Dir\classpath.txt" -Raw).Trim()
    $iadm01Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$iadm01Cp",
        "com.campx.iadm.lifecycle.Iadm01Application",
        "8099"
    ) -WorkingDirectory $iadm01Dir -RedirectStandardOutput "$logDir\iadm-01.log" -RedirectStandardError "$logDir\iadm-01.err" -WindowStyle Minimized -PassThru
    Write-Host "IADM-01 launched with PID $($iadm01Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "IADM-01 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3a1b. Launch IADM-02 Platform Configuration on port 8100
Write-Host "Starting IADM-02 Platform Configuration Service on port 8100 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$iadm02Dir = "$baseDir\services\administration-services\iadm-02-platform-config-service"
if (Test-Path "$iadm02Dir\classpath.txt") {
    $iadm02Cp = (Get-Content "$iadm02Dir\classpath.txt" -Raw).Trim()
    $iadm02Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$iadm02Cp",
        "com.campx.iadm.config.Iadm02Application",
        "8100"
    ) -WorkingDirectory $iadm02Dir -RedirectStandardOutput "$logDir\iadm-02.log" -RedirectStandardError "$logDir\iadm-02.err" -WindowStyle Minimized -PassThru
    Write-Host "IADM-02 launched with PID $($iadm02Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "IADM-02 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3a1c. Launch IADM-03 Identity & Access Governance on port 8101
Write-Host "Starting IADM-03 Identity Access Service on port 8101 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$iadm03Dir = "$baseDir\services\administration-services\iadm-03-identity-access-service"
if (Test-Path "$iadm03Dir\classpath.txt") {
    $iadm03Cp = (Get-Content "$iadm03Dir\classpath.txt" -Raw).Trim()
    $iadm03Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$iadm03Cp",
        "com.campx.iadm.access.Iadm03Application",
        "8101"
    ) -WorkingDirectory $iadm03Dir -RedirectStandardOutput "$logDir\iadm-03.log" -RedirectStandardError "$logDir\iadm-03.err" -WindowStyle Minimized -PassThru
    Write-Host "IADM-03 launched with PID $($iadm03Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "IADM-03 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3a1d. Launch IADM-04 Billing & Entitlements on port 8102
Write-Host "Starting IADM-04 Billing Entitlements Service on port 8102 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$iadm04Dir = "$baseDir\services\administration-services\iadm-04-billing-entitlements-service"
if (Test-Path "$iadm04Dir\classpath.txt") {
    $iadm04Cp = (Get-Content "$iadm04Dir\classpath.txt" -Raw).Trim()
    $iadm04Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$iadm04Cp",
        "com.campx.iadm.billing.Iadm04Application",
        "8102"
    ) -WorkingDirectory $iadm04Dir -RedirectStandardOutput "$logDir\iadm-04.log" -RedirectStandardError "$logDir\iadm-04.err" -WindowStyle Minimized -PassThru
    Write-Host "IADM-04 launched with PID $($iadm04Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "IADM-04 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3a1e. Launch IADM-05 Data Governance & Privacy on port 8103
Write-Host "Starting IADM-05 Data Governance Service on port 8103 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$iadm05Dir = "$baseDir\services\administration-services\iadm-05-data-governance-service"
if (Test-Path "$iadm05Dir\classpath.txt") {
    $iadm05Cp = (Get-Content "$iadm05Dir\classpath.txt" -Raw).Trim()
    $iadm05Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$iadm05Cp",
        "com.campx.iadm.governance.Iadm05Application",
        "8103"
    ) -WorkingDirectory $iadm05Dir -RedirectStandardOutput "$logDir\iadm-05.log" -RedirectStandardError "$logDir\iadm-05.err" -WindowStyle Minimized -PassThru
    Write-Host "IADM-05 launched with PID $($iadm05Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "IADM-05 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3a1f. Launch IADM-06 Platform Analytics & Usage Insights on port 8104
Write-Host "Starting IADM-06 Platform Analytics Service on port 8104 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$iadm06Dir = "$baseDir\services\administration-services\iadm-06-platform-analytics-service"
if (Test-Path "$iadm06Dir\classpath.txt") {
    $iadm06Cp = (Get-Content "$iadm06Dir\classpath.txt" -Raw).Trim()
    $iadm06Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$iadm06Cp",
        "com.campx.iadm.analytics.Iadm06Application",
        "8104"
    ) -WorkingDirectory $iadm06Dir -RedirectStandardOutput "$logDir\iadm-06.log" -RedirectStandardError "$logDir\iadm-06.err" -WindowStyle Minimized -PassThru
    Write-Host "IADM-06 launched with PID $($iadm06Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "IADM-06 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3a1g. Launch IADM-07 Security & Compliance Governance on port 8105
Write-Host "Starting IADM-07 Security & Compliance Governance Service on port 8105 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$iadm07Dir = "$baseDir\services\administration-services\iadm-07-security-compliance-service"
if (Test-Path "$iadm07Dir\classpath.txt") {
    $iadm07Cp = (Get-Content "$iadm07Dir\classpath.txt" -Raw).Trim()
    $iadm07Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$iadm07Cp",
        "com.campx.iadm.security.Iadm07Application",
        "8105"
    ) -WorkingDirectory $iadm07Dir -RedirectStandardOutput "$logDir\iadm-07.log" -RedirectStandardError "$logDir\iadm-07.err" -WindowStyle Minimized -PassThru
    Write-Host "IADM-07 launched with PID $($iadm07Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "IADM-07 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3a1h. Launch IADM-08 Audit, Health & Operations Oversight on port 8106
Write-Host "Starting IADM-08 Audit Health & Operations Service on port 8106 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$iadm08Dir = "$baseDir\services\administration-services\iadm-08-audit-health-ops-service"
if (Test-Path "$iadm08Dir\classpath.txt") {
    $iadm08Cp = (Get-Content "$iadm08Dir\classpath.txt" -Raw).Trim()
    $iadm08Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$iadm08Cp",
        "com.campx.iadm.ops.Iadm08Application",
        "8106"
    ) -WorkingDirectory $iadm08Dir -RedirectStandardOutput "$logDir\iadm-08.log" -RedirectStandardError "$logDir\iadm-08.err" -WindowStyle Minimized -PassThru
    Write-Host "IADM-08 launched with PID $($iadm08Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "IADM-08 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3a1i. Launch CADM-01 College Profile & Configuration on port 8107
Write-Host "Starting CADM-01 College Profile Service on port 8107 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$cadm01Dir = "$baseDir\services\administration-services\cadm-01-college-profile-service"
if (Test-Path "$cadm01Dir\classpath.txt") {
    $env:CAMPX_IADM02_BASE_URL = if ($env:CAMPX_IADM02_BASE_URL) { $env:CAMPX_IADM02_BASE_URL } else { "http://127.0.0.1:8100" }
    $cadm01Cp = (Get-Content "$cadm01Dir\classpath.txt" -Raw).Trim()
    $cadm01Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$cadm01Cp",
        "com.campx.cadm.profile.Cadm01Application",
        "8107"
    ) -WorkingDirectory $cadm01Dir -RedirectStandardOutput "$logDir\cadm-01.log" -RedirectStandardError "$logDir\cadm-01.err" -WindowStyle Minimized -PassThru
    Write-Host "CADM-01 launched with PID $($cadm01Proc.Id) (IADM-02 lookup base=$($env:CAMPX_IADM02_BASE_URL))" -ForegroundColor DarkGray
}
else {
    Write-Host "CADM-01 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3a1j. Launch CADM-02 User Management on port 8108
Write-Host "Starting CADM-02 User Management Service on port 8108 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$cadm02Dir = "$baseDir\services\administration-services\cadm-02-user-management-service"
if (Test-Path "$cadm02Dir\classpath.txt") {
    $cadm02Cp = (Get-Content "$cadm02Dir\classpath.txt" -Raw).Trim()
    $cadm02Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$cadm02Cp",
        "com.campx.cadm.users.Cadm02Application",
        "8108"
    ) -WorkingDirectory $cadm02Dir -RedirectStandardOutput "$logDir\cadm-02.log" -RedirectStandardError "$logDir\cadm-02.err" -WindowStyle Minimized -PassThru
    Write-Host "CADM-02 launched with PID $($cadm02Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "CADM-02 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3a1k. Launch CADM-03 Roles & Access on port 8109
Write-Host "Starting CADM-03 Roles & Access Service on port 8109 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$cadm03Dir = "$baseDir\services\administration-services\cadm-03-roles-access-service"
if (Test-Path "$cadm03Dir\classpath.txt") {
    $cadm03Cp = (Get-Content "$cadm03Dir\classpath.txt" -Raw).Trim()
    if (-not $env:CAMPX_CADM03_ALLOWLIST) {
        $env:CAMPX_CADM03_ALLOWLIST = "R08,R09,R10,R11,R33,R34,R35,R36,R39"
    }
    $cadm03Allowlist = $env:CAMPX_CADM03_ALLOWLIST
    $cadm03Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-Dcampx.cadm03.allowlist=$cadm03Allowlist",
        "-cp",
        "target\classes;$cadm03Cp",
        "com.campx.cadm.access.Cadm03Application",
        "8109"
    ) -WorkingDirectory $cadm03Dir -RedirectStandardOutput "$logDir\cadm-03.log" -RedirectStandardError "$logDir\cadm-03.err" -WindowStyle Minimized -PassThru
    Write-Host "CADM-03 launched with PID $($cadm03Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "CADM-03 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3a1l. Launch CADM-04 Student & Faculty Directory on port 8110
Write-Host "Starting CADM-04 Directory Service on port 8110 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$cadm04Dir = "$baseDir\services\administration-services\cadm-04-directory-service"
if (Test-Path "$cadm04Dir\classpath.txt") {
    $cadm04Cp = (Get-Content "$cadm04Dir\classpath.txt" -Raw).Trim()
    if (-not $env:CAMPX_CADM04_ALLOWLIST) {
        $env:CAMPX_CADM04_ALLOWLIST = "R04,R05,R08,R10,R31"
    }
    $cadm04Allowlist = $env:CAMPX_CADM04_ALLOWLIST
    $cadm04Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-Dcampx.cadm04.allowlist=$cadm04Allowlist",
        "-cp",
        "target\classes;$cadm04Cp",
        "com.campx.cadm.directory.Cadm04Application",
        "8110"
    ) -WorkingDirectory $cadm04Dir -RedirectStandardOutput "$logDir\cadm-04.log" -RedirectStandardError "$logDir\cadm-04.err" -WindowStyle Minimized -PassThru
    Write-Host "CADM-04 launched with PID $($cadm04Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "CADM-04 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3a1m. Launch CADM-05 Campus Resources & Operations on port 8111
Write-Host "Starting CADM-05 Campus Resources Service on port 8111 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$cadm05Dir = "$baseDir\services\administration-services\cadm-05-campus-resources-service"
if (Test-Path "$cadm05Dir\classpath.txt") {
    $cadm05Cp = (Get-Content "$cadm05Dir\classpath.txt" -Raw).Trim()
    if (-not $env:CAMPX_CADM05_ALLOWLIST) {
        $env:CAMPX_CADM05_ALLOWLIST = "R04,R05,R08,R31"
    }
    $cadm05Allowlist = $env:CAMPX_CADM05_ALLOWLIST
    $cadm05Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-Dcampx.cadm05.allowlist=$cadm05Allowlist",
        "-cp",
        "target\classes;$cadm05Cp",
        "com.campx.cadm.resources.Cadm05Application",
        "8111"
    ) -WorkingDirectory $cadm05Dir -RedirectStandardOutput "$logDir\cadm-05.log" -RedirectStandardError "$logDir\cadm-05.err" -WindowStyle Minimized -PassThru
    Write-Host "CADM-05 launched with PID $($cadm05Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "CADM-05 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3a1n. Launch CADM-06 Reporting & Analytics on port 8112
Write-Host "Starting CADM-06 Reporting & Analytics Service on port 8112 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$cadm06Dir = "$baseDir\services\administration-services\cadm-06-reporting-service"
if (Test-Path "$cadm06Dir\classpath.txt") {
    $cadm06Cp = (Get-Content "$cadm06Dir\classpath.txt" -Raw).Trim()
    if (-not $env:CAMPX_CADM06_ALLOWLIST) {
        $env:CAMPX_CADM06_ALLOWLIST = "R04,R05,R08,R31"
    }
    $cadm06Allowlist = $env:CAMPX_CADM06_ALLOWLIST
    $cadm06TestFixture = if ($env:CAMPX_CADM06_TEST_FIXTURE) { $env:CAMPX_CADM06_TEST_FIXTURE } else { "true" }
    $cadm06Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-Dcampx.cadm06.allowlist=$cadm06Allowlist",
        "-Dcampx.cadm06.testFixture=$cadm06TestFixture",
        "-cp",
        "target\classes;$cadm06Cp",
        "com.campx.cadm.reporting.Cadm06Application",
        "8112"
    ) -WorkingDirectory $cadm06Dir -RedirectStandardOutput "$logDir\cadm-06.log" -RedirectStandardError "$logDir\cadm-06.err" -WindowStyle Minimized -PassThru
    Write-Host "CADM-06 launched with PID $($cadm06Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "CADM-06 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3a1o. Launch CADM-07 Audit & Compliance on port 8113
Write-Host "Starting CADM-07 Audit & Compliance Service on port 8113 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$cadm07Dir = "$baseDir\services\administration-services\cadm-07-audit-compliance-service"
if (Test-Path "$cadm07Dir\classpath.txt") {
    $cadm07Cp = (Get-Content "$cadm07Dir\classpath.txt" -Raw).Trim()
    if (-not $env:CAMPX_CADM07_ALLOWLIST) {
        $env:CAMPX_CADM07_ALLOWLIST = "R04,R05,R08,R10,R31"
    }
    $cadm07Allowlist = $env:CAMPX_CADM07_ALLOWLIST
    $cadm07TestFixture = if ($env:CAMPX_CADM07_TEST_FIXTURE) { $env:CAMPX_CADM07_TEST_FIXTURE } else { "true" }
    $cadm07Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-Dcampx.cadm07.allowlist=$cadm07Allowlist",
        "-Dcampx.cadm07.testFixture=$cadm07TestFixture",
        "-cp",
        "target\classes;$cadm07Cp",
        "com.campx.cadm.auditcompliance.Cadm07Application",
        "8113"
    ) -WorkingDirectory $cadm07Dir -RedirectStandardOutput "$logDir\cadm-07.log" -RedirectStandardError "$logDir\cadm-07.err" -WindowStyle Minimized -PassThru
    Write-Host "CADM-07 launched with PID $($cadm07Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "CADM-07 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3a1p. Launch CADM-08 Integration & Data Sync on port 8114
Write-Host "Starting CADM-08 Integration & Data Sync Service on port 8114 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$cadm08Dir = "$baseDir\services\administration-services\cadm-08-integration-service"
if (Test-Path "$cadm08Dir\classpath.txt") {
    $cadm08Cp = (Get-Content "$cadm08Dir\classpath.txt" -Raw).Trim()
    if (-not $env:CAMPX_CADM08_ALLOWLIST) {
        $env:CAMPX_CADM08_ALLOWLIST = "R04,R05"
    }
    $cadm08Allowlist = $env:CAMPX_CADM08_ALLOWLIST
    $cadm08TestFixture = if ($env:CAMPX_CADM08_TEST_FIXTURE) { $env:CAMPX_CADM08_TEST_FIXTURE } else { "true" }
    $cadm08HistorySave = if ($env:CAMPX_CADM08_HISTORY_SAVE) { $env:CAMPX_CADM08_HISTORY_SAVE } else { "true" }
    $cadm08RealFlows = if ($env:CAMPX_CADM08_REAL_FLOWS) { $env:CAMPX_CADM08_REAL_FLOWS } else { "true" }
    $cadm08Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-Dcampx.cadm08.allowlist=$cadm08Allowlist",
        "-Dcampx.cadm08.testFixture=$cadm08TestFixture",
        "-Dcampx.cadm08.historySave=$cadm08HistorySave",
        "-Dcampx.cadm08.realFlows=$cadm08RealFlows",
        "-cp",
        "target\classes;$cadm08Cp",
        "com.campx.cadm.integration.Cadm08Application",
        "8114"
    ) -WorkingDirectory $cadm08Dir -RedirectStandardOutput "$logDir\cadm-08.log" -RedirectStandardError "$logDir\cadm-08.err" -WindowStyle Minimized -PassThru
    Write-Host "CADM-08 launched with PID $($cadm08Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "CADM-08 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# Path C + STM-07 IAM role port client base (student-service)
$env:CAMPX_IAM_DELEGATION_BASE_URL = "http://127.0.0.1:8081"

# 3a2. Launch Student Domain Service (STM-01 / STM-07 host) on port 8093
Write-Host "Starting STM-01 Student Domain Service on port 8093 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$stuDir = "$baseDir\services\student-services\student-service"
$stuCp = (Get-Content "$stuDir\classpath.txt" -Raw).Trim()

$stuProc = Start-Process -FilePath "java" -ArgumentList @(
    "-Xms32m",
    "-Xmx96m",
    "-Dcampx.persistence.mode=postgres",
    "-Dcampx.internal.auth.enabled=true",
    "-Dcampx.iam.delegation.baseUrl=http://127.0.0.1:8081",
    "-cp",
    "target\classes;$stuCp",
    "com.campx.student.StudentApplication",
    "8093"
) -WorkingDirectory $stuDir -RedirectStandardOutput "$logDir\stm-01.log" -RedirectStandardError "$logDir\stm-01.err" -WindowStyle Minimized -PassThru

Write-Host "STM-01 launched with PID $($stuProc.Id)" -ForegroundColor DarkGray

# 3b. Launch Lifecycle Management Service (STM-04) on port 8096
Write-Host "Starting STM-04 Student Lifecycle Service on port 8096 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$lifeDir = "$baseDir\services\student-services\lifecycle-service"
$lifeCp = (Get-Content "$lifeDir\classpath.txt" -Raw).Trim()

$lifeProc = Start-Process -FilePath "java" -ArgumentList @(
    "-Xms32m",
    "-Xmx96m",
    "-Dcampx.persistence.mode=postgres",
    "-Dcampx.internal.auth.enabled=true",
    "-cp",
    "target\classes;$lifeCp",
    "com.campx.lifecycle.LifecycleApplication",
    "8096"
) -WorkingDirectory $lifeDir -RedirectStandardOutput "$logDir\stm-04.log" -RedirectStandardError "$logDir\stm-04.err" -WindowStyle Minimized -PassThru

Write-Host "STM-04 launched with PID $($lifeProc.Id)" -ForegroundColor DarkGray

# 3b2. Launch ACD-01 Course Management Service on port 8083 (startup-script only; no service code change)
Write-Host "Starting ACD-01 Course Management Service on port 8083 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$crsDir = "$baseDir\services\academic-services\course-management-service"
if (Test-Path "$crsDir\classpath.txt") {
    $crsCp = (Get-Content "$crsDir\classpath.txt" -Raw).Trim()
    $crsProc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$crsCp",
        "com.campx.academic.course.CourseManagementApplication",
        "8083"
    ) -WorkingDirectory $crsDir -RedirectStandardOutput "$logDir\acd-01.log" -RedirectStandardError "$logDir\acd-01.err" -WindowStyle Minimized -PassThru
    Write-Host "ACD-01 launched with PID $($crsProc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "ACD-01 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3b3. Launch ACD-04 Batch Management Service on port 8086 (startup-script only)
Write-Host "Starting ACD-04 Batch Management Service on port 8086 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$batchDir = "$baseDir\services\academic-services\batch-management-service"
if (Test-Path "$batchDir\classpath.txt") {
    $batchCp = (Get-Content "$batchDir\classpath.txt" -Raw).Trim()
    $batchProc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$batchCp",
        "com.campx.academic.batch.BatchManagementApplication",
        "8086"
    ) -WorkingDirectory $batchDir -RedirectStandardOutput "$logDir\acd-04.log" -RedirectStandardError "$logDir\acd-04.err" -WindowStyle Minimized -PassThru
    Write-Host "ACD-04 launched with PID $($batchProc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "ACD-04 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3b4. Launch ACD-05 Timetable Management Service on port 8087 (startup-script only)
Write-Host "Starting ACD-05 Timetable Management Service on port 8087 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$ttDir = "$baseDir\services\academic-services\timetable-management-service"
if (Test-Path "$ttDir\classpath.txt") {
    $ttCp = (Get-Content "$ttDir\classpath.txt" -Raw).Trim()
    $ttProc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$ttCp",
        "com.campx.academic.timetable.TimetableManagementApplication",
        "8087"
    ) -WorkingDirectory $ttDir -RedirectStandardOutput "$logDir\acd-05.log" -RedirectStandardError "$logDir\acd-05.err" -WindowStyle Minimized -PassThru
    Write-Host "ACD-05 launched with PID $($ttProc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "ACD-05 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3c. Launch ACD-03 Subject Management Service on port 8085
Write-Host "Starting ACD-03 Subject Management Service on port 8085 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$subjDir = "$baseDir\services\academic-services\subject-management-service"
$subjCp = (Get-Content "$subjDir\classpath.txt" -Raw).Trim()

$subjProc = Start-Process -FilePath "java" -ArgumentList @(
    "-Xms32m",
    "-Xmx96m",
    "-Dcampx.persistence.mode=postgres",
    "-Dcampx.internal.auth.enabled=true",
    "-cp",
    "target\classes;$subjCp",
    "com.campx.academic.subject.SubjectManagementApplication",
    "8085"
) -WorkingDirectory $subjDir -RedirectStandardOutput "$logDir\acd-03.log" -RedirectStandardError "$logDir\acd-03.err" -WindowStyle Minimized -PassThru

Write-Host "ACD-03 launched with PID $($subjProc.Id)" -ForegroundColor DarkGray

# 3d. Launch ACD-06 Attendance Management Service on port 8088
Write-Host "Starting ACD-06 Attendance Management Service on port 8088 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$attDir = "$baseDir\services\attendance-services\attendance-service"
$attCp = (Get-Content "$attDir\classpath.txt" -Raw).Trim()

$attProc = Start-Process -FilePath "java" -ArgumentList @(
    "-Xms32m",
    "-Xmx96m",
    "-Dcampx.persistence.mode=postgres",
    "-Dcampx.internal.auth.enabled=true",
    "-cp",
    "target\classes;$attCp",
    "com.campx.academic.attendance.AttendanceManagementApplication",
    "8088"
) -WorkingDirectory $attDir -RedirectStandardOutput "$logDir\acd-06.log" -RedirectStandardError "$logDir\acd-06.err" -WindowStyle Minimized -PassThru

Write-Host "ACD-06 launched with PID $($attProc.Id)" -ForegroundColor DarkGray

# 3d2. Launch ACD-02 Curriculum Management Service on port 8084 (Wave D / G-RAM-01)
Write-Host "Starting ACD-02 Curriculum Management Service on port 8084 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$curDir = "$baseDir\services\academic-services\curriculum-service"
if (Test-Path "$curDir\classpath.txt") {
    $curCp = (Get-Content "$curDir\classpath.txt" -Raw).Trim()
    $curProc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$curCp",
        "com.campx.academic.curriculum.CurriculumManagementApplication",
        "8084"
    ) -WorkingDirectory $curDir -RedirectStandardOutput "$logDir\acd-02.log" -RedirectStandardError "$logDir\acd-02.err" -WindowStyle Minimized -PassThru
    Write-Host "ACD-02 launched with PID $($curProc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "ACD-02 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3d3. Launch ACD-07 Academic Calendar Service on port 8089 (Wave D / G-RAM-01)
Write-Host "Starting ACD-07 Academic Calendar Service on port 8089 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$calDir = "$baseDir\services\academic-services\academic-calendar-service"
if (Test-Path "$calDir\classpath.txt") {
    $calCp = (Get-Content "$calDir\classpath.txt" -Raw).Trim()
    $calProc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$calCp",
        "com.campx.academic.calendar.AcademicCalendarApplication",
        "8089"
    ) -WorkingDirectory $calDir -RedirectStandardOutput "$logDir\acd-07.log" -RedirectStandardError "$logDir\acd-07.err" -WindowStyle Minimized -PassThru
    Write-Host "ACD-07 launched with PID $($calProc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "ACD-07 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3d4. Launch ACD-08 Learning Resources Service on port 8090 (Wave D / G-RAM-01)
Write-Host "Starting ACD-08 Learning Resources Service on port 8090 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$lrDir = "$baseDir\services\lms-services\learning-resource-service"
if (Test-Path "$lrDir\classpath.txt") {
    $lrCp = (Get-Content "$lrDir\classpath.txt" -Raw).Trim()
    $lrProc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$lrCp",
        "com.campx.academic.resource.LearningResourceApplication",
        "8090"
    ) -WorkingDirectory $lrDir -RedirectStandardOutput "$logDir\acd-08.log" -RedirectStandardError "$logDir\acd-08.err" -WindowStyle Minimized -PassThru
    Write-Host "ACD-08 launched with PID $($lrProc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "ACD-08 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3d5. Launch ACD-09 Assessment Mapping Service on port 8091 (Wave D / G-RAM-01)
Write-Host "Starting ACD-09 Assessment Mapping Service on port 8091 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$asmDir = "$baseDir\services\academic-services\assessment-mapping-service"
if (Test-Path "$asmDir\classpath.txt") {
    $asmCp = (Get-Content "$asmDir\classpath.txt" -Raw).Trim()
    $asmProc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$asmCp",
        "com.campx.academic.assessment.AssessmentMappingApplication",
        "8091"
    ) -WorkingDirectory $asmDir -RedirectStandardOutput "$logDir\acd-09.log" -RedirectStandardError "$logDir\acd-09.err" -WindowStyle Minimized -PassThru
    Write-Host "ACD-09 launched with PID $($asmProc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "ACD-09 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3e. Launch ACD-10 Reporting & Analytics Service on port 8092
Write-Host "Starting ACD-10 Reporting & Analytics Service on port 8092 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$anlDir = "$baseDir\services\analytics-services\analytics-service"
$anlCp = (Get-Content "$anlDir\classpath.txt" -Raw).Trim()

$anlProc = Start-Process -FilePath "java" -ArgumentList @(
    "-Xms32m",
    "-Xmx96m",
    "-Dcampx.persistence.mode=postgres",
    "-Dcampx.internal.auth.enabled=true",
    "-cp",
    "target\classes;$anlCp",
    "com.campx.academic.analytics.AnalyticsApplication",
    "8092"
) -WorkingDirectory $anlDir -RedirectStandardOutput "$logDir\acd-10.log" -RedirectStandardError "$logDir\acd-10.err" -WindowStyle Minimized -PassThru

Write-Host "ACD-10 launched with PID $($anlProc.Id)" -ForegroundColor DarkGray

# 3f. Launch HRM-01 Employee Information Service on port 8115
Write-Host "Starting HRM-01 Employee Information Service on port 8115 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$hrm01Dir = "$baseDir\services\hrm-services\hrm-01-employee-info-service"
if (Test-Path "$hrm01Dir\classpath.txt") {
    $hrm01Cp = (Get-Content "$hrm01Dir\classpath.txt" -Raw).Trim()
    $hrm01Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$hrm01Cp",
        "com.campx.hrm.employee.Hrm01Application",
        "8115"
    ) -WorkingDirectory $hrm01Dir -RedirectStandardOutput "$logDir\hrm-01.log" -RedirectStandardError "$logDir\hrm-01.err" -WindowStyle Minimized -PassThru
    Write-Host "HRM-01 launched with PID $($hrm01Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "HRM-01 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3g. Launch HRM-02 Leave Management Service on port 8116
Write-Host "Starting HRM-02 Leave Management Service on port 8116 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$hrm02Dir = "$baseDir\services\hrm-services\hrm-02-leave-management-service"
if (Test-Path "$hrm02Dir\classpath.txt") {
    $hrm02Cp = (Get-Content "$hrm02Dir\classpath.txt" -Raw).Trim()
    $hrm02Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$hrm02Cp",
        "com.campx.hrm.leave.Hrm02Application",
        "8116"
    ) -WorkingDirectory $hrm02Dir -RedirectStandardOutput "$logDir\hrm-02.log" -RedirectStandardError "$logDir\hrm-02.err" -WindowStyle Minimized -PassThru
    Write-Host "HRM-02 launched with PID $($hrm02Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "HRM-02 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3h. Launch HRM-03 Attendance Management Service on port 8117
Write-Host "Starting HRM-03 Attendance Management Service on port 8117 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$hrm03Dir = "$baseDir\services\hrm-services\hrm-03-attendance-service"
if (Test-Path "$hrm03Dir\classpath.txt") {
    $hrm03Cp = (Get-Content "$hrm03Dir\classpath.txt" -Raw).Trim()
    $hrm03Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$hrm03Cp",
        "com.campx.hrm.attendance.Hrm03Application",
        "8117"
    ) -WorkingDirectory $hrm03Dir -RedirectStandardOutput "$logDir\hrm-03.log" -RedirectStandardError "$logDir\hrm-03.err" -WindowStyle Minimized -PassThru
    Write-Host "HRM-03 launched with PID $($hrm03Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "HRM-03 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3i. Launch HRM-04 Performance Management Service on port 8118
Write-Host "Starting HRM-04 Performance Management Service on port 8118 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$hrm04Dir = "$baseDir\services\hrm-services\hrm-04-performance-service"
if (Test-Path "$hrm04Dir\classpath.txt") {
    $hrm04Cp = (Get-Content "$hrm04Dir\classpath.txt" -Raw).Trim()
    $hrm04Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$hrm04Cp",
        "com.campx.hrm.performance.Hrm04Application",
        "8118"
    ) -WorkingDirectory $hrm04Dir -RedirectStandardOutput "$logDir\hrm-04.log" -RedirectStandardError "$logDir\hrm-04.err" -WindowStyle Minimized -PassThru
    Write-Host "HRM-04 launched with PID $($hrm04Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "HRM-04 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3j. Launch HRM-05 Payroll Fixation Service on port 8119
Write-Host "Starting HRM-05 Payroll Fixation Service on port 8119 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$hrm05Dir = "$baseDir\services\hrm-services\hrm-05-payroll-fixation-service"
if (Test-Path "$hrm05Dir\classpath.txt") {
    $hrm05Cp = (Get-Content "$hrm05Dir\classpath.txt" -Raw).Trim()
    $hrm05Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$hrm05Cp",
        "com.campx.hrm.payroll.Hrm05Application",
        "8119"
    ) -WorkingDirectory $hrm05Dir -RedirectStandardOutput "$logDir\hrm-05.log" -RedirectStandardError "$logDir\hrm-05.err" -WindowStyle Minimized -PassThru
    Write-Host "HRM-05 launched with PID $($hrm05Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "HRM-05 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 3k. Launch HRM-06 Recruitment & Onboarding Service on port 8120
Write-Host "Starting HRM-06 Recruitment & Onboarding Service on port 8120 (-Xms32m -Xmx96m)..." -ForegroundColor Cyan
$hrm06Dir = "$baseDir\services\hrm-services\hrm-06-recruitment-onboarding-service"
if (Test-Path "$hrm06Dir\classpath.txt") {
    $hrm06Cp = (Get-Content "$hrm06Dir\classpath.txt" -Raw).Trim()
    $hrm06Proc = Start-Process -FilePath "java" -ArgumentList @(
        "-Xms32m",
        "-Xmx96m",
        "-Dcampx.persistence.mode=postgres",
        "-Dcampx.internal.auth.enabled=true",
        "-cp",
        "target\classes;$hrm06Cp",
        "com.campx.hrm.recruitment.Hrm06Application",
        "8120"
    ) -WorkingDirectory $hrm06Dir -RedirectStandardOutput "$logDir\hrm-06.log" -RedirectStandardError "$logDir\hrm-06.err" -WindowStyle Minimized -PassThru
    Write-Host "HRM-06 launched with PID $($hrm06Proc.Id)" -ForegroundColor DarkGray
}
else {
    Write-Host "HRM-06 classpath.txt missing - skip launch (build module first)" -ForegroundColor Yellow
}

# 4. Launch API Gateway on port 8080
Write-Host "Starting API Gateway on port 8080 (-Xms64m -Xmx192m)..." -ForegroundColor Cyan
$gwDir = "$baseDir\api-gateway"
$gwCp = (Get-Content "$gwDir\classpath.txt" -Raw).Trim()

$gwProc = Start-Process -FilePath "java" -ArgumentList @(
    "-Xms64m",
    "-Xmx192m",
    "-Dcampx.persistence.mode=postgres",
    "-Dcampx.internal.auth.enabled=true",
    "-Dcampx.gateway.connect.timeout.local.ms=3000",
    "-Dcampx.gateway.read.timeout.local.ms=30000",
    "-cp",
    "target\classes;$gwCp",
    "com.campx.gateway.ApiGatewayApplication",
    "8080"
) -WorkingDirectory $gwDir -RedirectStandardOutput "$logDir\api-gateway.log" -RedirectStandardError "$logDir\api-gateway.err" -WindowStyle Minimized -PassThru

Write-Host "API Gateway launched with PID $($gwProc.Id)" -ForegroundColor DarkGray

# 5. Launch Next.js Frontend on port 3000
Write-Host "Starting Next.js Development Server on port 3000 with test session support..." -ForegroundColor Cyan
$feDir = "$baseDir\frontend"

# We set ENABLE_TEST_SESSION=true so test sessions and personas are enabled in dev
$env:ENABLE_TEST_SESSION = "true"

$feProc = Start-Process -FilePath "node.exe" -ArgumentList @(
    "node_modules\next\dist\bin\next",
    "dev",
    "-p",
    "3000"
) -WorkingDirectory $feDir -RedirectStandardOutput "$logDir\frontend.log" -RedirectStandardError "$logDir\frontend.err" -WindowStyle Minimized -PassThru

Write-Host "Next.js launched with PID $($feProc.Id)" -ForegroundColor DarkGray

# 6. Wait for health checks
Write-Host "Waiting for services to become healthy..." -ForegroundColor Yellow
$docReady = $false
$iamReady = $false
$stuReady = $false
$lifeReady = $false
$crsReady = $false
$batchReady = $false
$ttReady = $false
$subjReady = $false
$attReady = $false
$curReady = $false
$calReady = $false
$lrReady = $false
$asmReady = $false
$anlReady = $false
$gwReady = $false
$feReady = $false
$timeout = [DateTime]::Now.AddSeconds(120)

while ([DateTime]::Now -lt $timeout -and (-not $docReady -or -not $iamReady -or -not $stuReady -or -not $lifeReady -or -not $crsReady -or -not $batchReady -or -not $ttReady -or -not $subjReady -or -not $attReady -or -not $curReady -or -not $calReady -or -not $lrReady -or -not $asmReady -or -not $anlReady -or -not $gwReady -or -not $feReady)) {
    Start-Sleep -Seconds 2

    if (-not $iamReady) {
        $conn = Get-NetTCPConnection -LocalPort 8081 -State Listen -ErrorAction SilentlyContinue
        if ($conn) {
            $iamReady = $true
            Write-Host "[+] Institute Admin / IAM (8081) is LISTENING" -ForegroundColor Green
        }
    }

    if (-not $stuReady) {
        try {
            $r = Invoke-WebRequest -Uri "http://127.0.0.1:8093/actuator/health" -UseBasicParsing -TimeoutSec 2 -ErrorAction SilentlyContinue
            if ($r -and ($r.StatusCode -eq 200 -or $r.StatusCode -eq 401 -or $r.StatusCode -eq 403)) {
                $stuReady = $true
                Write-Host "[+] Student Service (8093) is HEALTHY" -ForegroundColor Green
            }
        }
        catch {
            $code = $null
            if ($_.Exception.Response) { $code = [int]$_.Exception.Response.StatusCode }
            if ($code -eq 401 -or $code -eq 403) {
                $stuReady = $true
                Write-Host "[+] Student Service (8093) is UP (auth challenge)" -ForegroundColor Green
            }
        }
    }

    if (-not $docReady) {
        try {
            $r = Invoke-WebRequest -Uri "http://127.0.0.1:8098/health" -UseBasicParsing -TimeoutSec 2 -ErrorAction SilentlyContinue
            if ($r -and $r.StatusCode -eq 200) {
                $docReady = $true
                Write-Host "[+] Document Service (8098) is HEALTHY" -ForegroundColor Green
            }
        }
        catch {}
    }

    if (-not $lifeReady) {
        try {
            $r = Invoke-WebRequest -Uri "http://127.0.0.1:8096/health" -UseBasicParsing -TimeoutSec 2 -ErrorAction SilentlyContinue
            if ($r -and $r.StatusCode -eq 200) {
                $lifeReady = $true
                Write-Host "[+] Lifecycle Service (8096) is HEALTHY" -ForegroundColor Green
            }
        }
        catch {}
    }

    if (-not $crsReady) {
        $conn = Get-NetTCPConnection -LocalPort 8083 -State Listen -ErrorAction SilentlyContinue
        if ($conn) {
            $crsReady = $true
            Write-Host "[+] Course Management / ACD-01 (8083) is LISTENING" -ForegroundColor Green
        }
    }

    if (-not $batchReady) {
        if (-not (Test-Path "$batchDir\classpath.txt")) {
            $batchReady = $true
        }
        else {
            try {
                $r = Invoke-WebRequest -Uri "http://127.0.0.1:8086/actuator/health" -UseBasicParsing -TimeoutSec 2 -ErrorAction SilentlyContinue
                if ($r -and $r.StatusCode -eq 200) {
                    $batchReady = $true
                    Write-Host "[+] Batch Management / ACD-04 (8086) is HEALTHY" -ForegroundColor Green
                }
            }
            catch {}
        }
    }

    if (-not $ttReady) {
        if (-not (Test-Path "$ttDir\classpath.txt")) {
            $ttReady = $true
        }
        else {
            try {
                $r = Invoke-WebRequest -Uri "http://127.0.0.1:8087/actuator/health" -UseBasicParsing -TimeoutSec 2 -ErrorAction SilentlyContinue
                if ($r -and $r.StatusCode -eq 200) {
                    $ttReady = $true
                    Write-Host "[+] Timetable Management / ACD-05 (8087) is HEALTHY" -ForegroundColor Green
                }
            }
            catch {}
        }
    }

    if (-not $subjReady) {
        try {
            $r = Invoke-WebRequest -Uri "http://127.0.0.1:8085/metrics" -UseBasicParsing -TimeoutSec 2 -ErrorAction SilentlyContinue
            if ($r -and $r.StatusCode -eq 200) {
                $subjReady = $true
                Write-Host "[+] Subject Service (8085) is HEALTHY" -ForegroundColor Green
            }
        }
        catch {}
    }

    if (-not $attReady) {
        try {
            $r = Invoke-WebRequest -Uri "http://127.0.0.1:8088/metrics" -UseBasicParsing -TimeoutSec 2 -ErrorAction SilentlyContinue
            if ($r -and $r.StatusCode -eq 200) {
                $attReady = $true
                Write-Host "[+] Attendance Service (8088) is HEALTHY" -ForegroundColor Green
            }
        }
        catch {}
    }

    if (-not $curReady) {
        if (-not (Test-Path "$curDir\classpath.txt")) {
            $curReady = $true
        }
        else {
            try {
                $r = Invoke-WebRequest -Uri "http://127.0.0.1:8084/actuator/health" -UseBasicParsing -TimeoutSec 2 -ErrorAction SilentlyContinue
                if ($r -and ($r.StatusCode -eq 200 -or $r.StatusCode -eq 401 -or $r.StatusCode -eq 403)) {
                    $curReady = $true
                    Write-Host "[+] Curriculum / ACD-02 (8084) is HEALTHY" -ForegroundColor Green
                }
            }
            catch {
                $code = $null
                if ($_.Exception.Response) { $code = [int]$_.Exception.Response.StatusCode }
                if ($code -eq 401 -or $code -eq 403) {
                    $curReady = $true
                    Write-Host "[+] Curriculum / ACD-02 (8084) is UP (auth challenge)" -ForegroundColor Green
                }
            }
        }
    }

    if (-not $calReady) {
        if (-not (Test-Path "$calDir\classpath.txt")) {
            $calReady = $true
        }
        else {
            try {
                $r = Invoke-WebRequest -Uri "http://127.0.0.1:8089/actuator/health" -UseBasicParsing -TimeoutSec 2 -ErrorAction SilentlyContinue
                if ($r -and $r.StatusCode -eq 200) {
                    $calReady = $true
                    Write-Host "[+] Academic Calendar / ACD-07 (8089) is HEALTHY" -ForegroundColor Green
                }
            }
            catch {}
        }
    }

    if (-not $lrReady) {
        if (-not (Test-Path "$lrDir\classpath.txt")) {
            $lrReady = $true
        }
        else {
            try {
                $r = Invoke-WebRequest -Uri "http://127.0.0.1:8090/actuator/health" -UseBasicParsing -TimeoutSec 2 -ErrorAction SilentlyContinue
                if ($r -and $r.StatusCode -eq 200) {
                    $lrReady = $true
                    Write-Host "[+] Learning Resources / ACD-08 (8090) is HEALTHY" -ForegroundColor Green
                }
            }
            catch {}
        }
    }

    if (-not $asmReady) {
        if (-not (Test-Path "$asmDir\classpath.txt")) {
            $asmReady = $true
        }
        else {
            try {
                $r = Invoke-WebRequest -Uri "http://127.0.0.1:8091/actuator/health" -UseBasicParsing -TimeoutSec 2 -ErrorAction SilentlyContinue
                if ($r -and ($r.StatusCode -eq 200 -or $r.StatusCode -eq 401 -or $r.StatusCode -eq 403)) {
                    $asmReady = $true
                    Write-Host "[+] Assessment Mapping / ACD-09 (8091) is HEALTHY" -ForegroundColor Green
                }
            }
            catch {
                $code = $null
                if ($_.Exception.Response) { $code = [int]$_.Exception.Response.StatusCode }
                if ($code -eq 401 -or $code -eq 403) {
                    $asmReady = $true
                    Write-Host "[+] Assessment Mapping / ACD-09 (8091) is UP (auth challenge)" -ForegroundColor Green
                }
            }
        }
    }

    if (-not $anlReady) {
        try {
            $r = Invoke-WebRequest -Uri "http://127.0.0.1:8092/metrics" -UseBasicParsing -TimeoutSec 2 -ErrorAction SilentlyContinue
            if ($r -and $r.StatusCode -eq 200) {
                $anlReady = $true
                Write-Host "[+] Analytics Service (8092) is HEALTHY" -ForegroundColor Green
            }
        }
        catch {}
    }

    if (-not $gwReady) {
        try {
            $r = Invoke-WebRequest -Uri "http://127.0.0.1:8080/actuator/health" -UseBasicParsing -TimeoutSec 2 -ErrorAction SilentlyContinue
            if ($r -and $r.StatusCode -eq 200) {
                $gwReady = $true
                Write-Host "[+] API Gateway (8080) is HEALTHY" -ForegroundColor Green
            }
        }
        catch {}
    }

    if (-not $feReady) {
        try {
            $r = Invoke-WebRequest -Uri "http://127.0.0.1:3000/login" -UseBasicParsing -TimeoutSec 3 -ErrorAction SilentlyContinue
            if ($r -and $r.StatusCode -eq 200) {
                $feReady = $true
                Write-Host "[+] Frontend (3000) is HEALTHY" -ForegroundColor Green
            }
        }
        catch {}
    }
}

if (-not $docReady -or -not $iamReady -or -not $stuReady -or -not $lifeReady -or -not $subjReady -or -not $attReady -or -not $anlReady -or -not $gwReady -or -not $feReady) {
    Write-Host "WARNING: Stack may still be initializing (doc=$docReady, iam=$iamReady, stu=$stuReady, life=$lifeReady, subj=$subjReady, att=$attReady, anl=$anlReady, gw=$gwReady, fe=$feReady)" -ForegroundColor Yellow
}
else {
    Write-Host "ALL REQUIRED SERVICES READY!" -ForegroundColor Green
}

# Run check_stack to show summary
& "$baseDir\scripts\dev\check_stack.ps1"

Write-Host "`n[Daemon] Supervisor keeping services alive with active health watchdog..." -ForegroundColor Cyan

function Ensure-Service([int]$port, [scriptblock]$startBlock, [string]$name) {
    # Only Listen counts as healthy — TIME_WAIT/FinWait after a kill must not block respawn.
    $conn = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
    if (-not $conn) {
        Write-Host "[Watchdog] Port $port ($name) is down. Launching..." -ForegroundColor Yellow
        & $startBlock
        Start-Sleep -Seconds 2
    }
}

while ($true) {
    Start-Sleep -Seconds 5

    # Watch Institute Admin / IAM (8081)
    Ensure-Service 8081 {
        Start-Process -FilePath "java" -ArgumentList @(
            "-Xms32m", "-Xmx128m",
            "-Dcampx.persistence.mode=postgres",
            "-Dcampx.internal.auth.enabled=true",
            "-cp", "target\classes;$iamCp",
            "com.campx.admin.institute.InstituteAdminApplication", "8081"
        ) -WorkingDirectory $iamDir -RedirectStandardOutput "$logDir\adm-01.log" -RedirectStandardError "$logDir\adm-01.err" -WindowStyle Minimized
    } "Institute Admin"

    # Watch Student Domain Service (8093)
    Ensure-Service 8093 {
        $env:CAMPX_IAM_DELEGATION_BASE_URL = "http://127.0.0.1:8081"
        Start-Process -FilePath "java" -ArgumentList @(
            "-Xms32m", "-Xmx96m",
            "-Dcampx.persistence.mode=postgres",
            "-Dcampx.internal.auth.enabled=true",
            "-Dcampx.iam.delegation.baseUrl=http://127.0.0.1:8081",
            "-cp", "target\classes;$stuCp",
            "com.campx.student.StudentApplication", "8093"
        ) -WorkingDirectory $stuDir -RedirectStandardOutput "$logDir\stm-01.log" -RedirectStandardError "$logDir\stm-01.err" -WindowStyle Minimized
    } "Student Service"
    
    # Watch Lifecycle Service (8096)
    Ensure-Service 8096 {
        Start-Process -FilePath "java" -ArgumentList @(
            "-Xms32m", "-Xmx96m",
            "-Dcampx.persistence.mode=postgres",
            "-Dcampx.internal.auth.enabled=true",
            "-cp", "target\classes;$lifeCp",
            "com.campx.lifecycle.LifecycleApplication", "8096"
        ) -WorkingDirectory $lifeDir -RedirectStandardOutput "$logDir\stm-04.log" -RedirectStandardError "$logDir\stm-04.err" -WindowStyle Minimized
    } "Lifecycle Service"

    # Watch Document Service (8098)
    Ensure-Service 8098 {
        Start-Process -FilePath "java" -ArgumentList @(
            "-Xms32m", "-Xmx96m",
            "-Dcampx.persistence.mode=postgres",
            "-Dcampx.internal.auth.enabled=true",
            "-cp", "target\classes;$docCp",
            "com.campx.document.DocumentApplication", "8098"
        ) -WorkingDirectory $docDir -RedirectStandardOutput "$logDir\stm-06.log" -RedirectStandardError "$logDir\stm-06.err" -WindowStyle Minimized
    } "Document Service"

    # Watch Course Management Service (8083)
    if (Test-Path "$crsDir\classpath.txt") {
        Ensure-Service 8083 {
            Start-Process -FilePath "java" -ArgumentList @(
                "-Xms32m", "-Xmx96m",
                "-Dcampx.persistence.mode=postgres",
                "-Dcampx.internal.auth.enabled=true",
                "-cp", "target\classes;$crsCp",
                "com.campx.academic.course.CourseManagementApplication", "8083"
            ) -WorkingDirectory $crsDir -RedirectStandardOutput "$logDir\acd-01.log" -RedirectStandardError "$logDir\acd-01.err" -WindowStyle Minimized
        } "Course Management"
    }

    # Watch Batch Management Service (8086)
    if (Test-Path "$batchDir\classpath.txt") {
        Ensure-Service 8086 {
            Start-Process -FilePath "java" -ArgumentList @(
                "-Xms32m", "-Xmx96m",
                "-Dcampx.persistence.mode=postgres",
                "-Dcampx.internal.auth.enabled=true",
                "-cp", "target\classes;$batchCp",
                "com.campx.academic.batch.BatchManagementApplication", "8086"
            ) -WorkingDirectory $batchDir -RedirectStandardOutput "$logDir\acd-04.log" -RedirectStandardError "$logDir\acd-04.err" -WindowStyle Minimized
        } "Batch Management"
    }

    # Watch Timetable Management Service (8087)
    if (Test-Path "$ttDir\classpath.txt") {
        Ensure-Service 8087 {
            Start-Process -FilePath "java" -ArgumentList @(
                "-Xms32m", "-Xmx96m",
                "-Dcampx.persistence.mode=postgres",
                "-Dcampx.internal.auth.enabled=true",
                "-cp", "target\classes;$ttCp",
                "com.campx.academic.timetable.TimetableManagementApplication", "8087"
            ) -WorkingDirectory $ttDir -RedirectStandardOutput "$logDir\acd-05.log" -RedirectStandardError "$logDir\acd-05.err" -WindowStyle Minimized
        } "Timetable Management"
    }

    # Watch Subject Service (8085)
    Ensure-Service 8085 {
        Start-Process -FilePath "java" -ArgumentList @(
            "-Xms32m", "-Xmx96m",
            "-Dcampx.persistence.mode=postgres",
            "-Dcampx.internal.auth.enabled=true",
            "-cp", "target\classes;$subjCp",
            "com.campx.academic.subject.SubjectManagementApplication", "8085"
        ) -WorkingDirectory $subjDir -RedirectStandardOutput "$logDir\acd-03.log" -RedirectStandardError "$logDir\acd-03.err" -WindowStyle Minimized
    } "Subject Service"

    # Watch Attendance Service (8088)
    Ensure-Service 8088 {
        Start-Process -FilePath "java" -ArgumentList @(
            "-Xms32m", "-Xmx96m",
            "-Dcampx.persistence.mode=postgres",
            "-Dcampx.internal.auth.enabled=true",
            "-cp", "target\classes;$attCp",
            "com.campx.academic.attendance.AttendanceManagementApplication", "8088"
        ) -WorkingDirectory $attDir -RedirectStandardOutput "$logDir\acd-06.log" -RedirectStandardError "$logDir\acd-06.err" -WindowStyle Minimized
    } "Attendance Service"

    # Watch Curriculum Service (8084) — Wave D
    if (Test-Path "$curDir\classpath.txt") {
        Ensure-Service 8084 {
            Start-Process -FilePath "java" -ArgumentList @(
                "-Xms32m", "-Xmx96m",
                "-Dcampx.persistence.mode=postgres",
                "-Dcampx.internal.auth.enabled=true",
                "-cp", "target\classes;$curCp",
                "com.campx.academic.curriculum.CurriculumManagementApplication", "8084"
            ) -WorkingDirectory $curDir -RedirectStandardOutput "$logDir\acd-02.log" -RedirectStandardError "$logDir\acd-02.err" -WindowStyle Minimized
        } "Curriculum Management"
    }

    # Watch Academic Calendar Service (8089) — Wave D
    if (Test-Path "$calDir\classpath.txt") {
        Ensure-Service 8089 {
            Start-Process -FilePath "java" -ArgumentList @(
                "-Xms32m", "-Xmx96m",
                "-Dcampx.persistence.mode=postgres",
                "-Dcampx.internal.auth.enabled=true",
                "-cp", "target\classes;$calCp",
                "com.campx.academic.calendar.AcademicCalendarApplication", "8089"
            ) -WorkingDirectory $calDir -RedirectStandardOutput "$logDir\acd-07.log" -RedirectStandardError "$logDir\acd-07.err" -WindowStyle Minimized
        } "Academic Calendar"
    }

    # Watch Learning Resources Service (8090) — Wave D
    if (Test-Path "$lrDir\classpath.txt") {
        Ensure-Service 8090 {
            Start-Process -FilePath "java" -ArgumentList @(
                "-Xms32m", "-Xmx96m",
                "-Dcampx.persistence.mode=postgres",
                "-Dcampx.internal.auth.enabled=true",
                "-cp", "target\classes;$lrCp",
                "com.campx.academic.resource.LearningResourceApplication", "8090"
            ) -WorkingDirectory $lrDir -RedirectStandardOutput "$logDir\acd-08.log" -RedirectStandardError "$logDir\acd-08.err" -WindowStyle Minimized
        } "Learning Resources"
    }

    # Watch Assessment Mapping Service (8091) — Wave D
    if (Test-Path "$asmDir\classpath.txt") {
        Ensure-Service 8091 {
            Start-Process -FilePath "java" -ArgumentList @(
                "-Xms32m", "-Xmx96m",
                "-Dcampx.persistence.mode=postgres",
                "-Dcampx.internal.auth.enabled=true",
                "-cp", "target\classes;$asmCp",
                "com.campx.academic.assessment.AssessmentMappingApplication", "8091"
            ) -WorkingDirectory $asmDir -RedirectStandardOutput "$logDir\acd-09.log" -RedirectStandardError "$logDir\acd-09.err" -WindowStyle Minimized
        } "Assessment Mapping"
    }

    # Watch Analytics Service (8092)
    Ensure-Service 8092 {
        Start-Process -FilePath "java" -ArgumentList @(
            "-Xms32m", "-Xmx96m",
            "-Dcampx.persistence.mode=postgres",
            "-Dcampx.internal.auth.enabled=true",
            "-cp", "target\classes;$anlCp",
            "com.campx.academic.analytics.AnalyticsApplication", "8092"
        ) -WorkingDirectory $anlDir -RedirectStandardOutput "$logDir\acd-10.log" -RedirectStandardError "$logDir\acd-10.err" -WindowStyle Minimized
    } "Analytics Service"

    # Watch API Gateway (8080)
    Ensure-Service 8080 {
        Start-Process -FilePath "java" -ArgumentList @(
            "-Xms64m", "-Xmx192m",
            "-Dcampx.persistence.mode=postgres",
            "-Dcampx.internal.auth.enabled=true",
            "-Dcampx.gateway.connect.timeout.local.ms=3000",
            "-Dcampx.gateway.read.timeout.local.ms=30000",
            "-cp", "target\classes;$gwCp",
            "com.campx.gateway.ApiGatewayApplication", "8080"
        ) -WorkingDirectory $gwDir -RedirectStandardOutput "$logDir\api-gateway.log" -RedirectStandardError "$logDir\api-gateway.err" -WindowStyle Minimized
    } "API Gateway"

    # Watch Frontend (3000)
    Ensure-Service 3000 {
        $env:ENABLE_TEST_SESSION = "true"
        Start-Process -FilePath "node.exe" -ArgumentList @(
            "node_modules\next\dist\bin\next", "dev", "-p", "3000"
        ) -WorkingDirectory $feDir -RedirectStandardOutput "$logDir\frontend.log" -RedirectStandardError "$logDir\frontend.err" -WindowStyle Minimized
    } "Frontend"
}
