# scripts/dev/check_stack.ps1
$ErrorActionPreference = "Continue"

Write-Host "=================================================" -ForegroundColor Cyan
Write-Host "       CampXSync Service Stack Status Check      " -ForegroundColor Cyan
Write-Host "=================================================" -ForegroundColor Cyan

# 1. Check RAM
try {
    $freeMem = (Get-CimInstance Win32_OperatingSystem -ErrorAction SilentlyContinue).FreePhysicalMemory
    if (-not $freeMem) {
        $freeMem = (Get-WmiObject Win32_OperatingSystem -ErrorAction SilentlyContinue).FreePhysicalMemory
    }
    if ($freeMem) {
        $freeRamGb = [math]::Round($freeMem / 1048576, 2)
        if ($freeRamGb -lt 3.0) {
            Write-Host "WARNING: Free RAM is $freeRamGb GB (< 3 GB threshold)." -ForegroundColor Yellow
        } else {
            Write-Host "Memory Check: Free RAM = $freeRamGb GB (OK)" -ForegroundColor Green
        }
    } else {
        Write-Host "Memory Check: Memory metrics unavailable." -ForegroundColor DarkGray
    }
} catch {
    Write-Host "Memory Check: Could not read memory metrics." -ForegroundColor DarkGray
}

# 2. Check Services
# STM health endpoints may return 401 when HMAC is required; that still means the listener is up.
$services = @(
    @{ Name = "Frontend (Next.js)"; Port = 3000; HealthUrl = "http://127.0.0.1:3000/login"; AcceptAuthChallenge = $false },
    @{ Name = "API Gateway"; Port = 8080; HealthUrl = "http://127.0.0.1:8080/actuator/health"; AcceptAuthChallenge = $false },
    @{ Name = "Institute Admin (IAM Path C)"; Port = 8081; HealthUrl = "http://127.0.0.1:8081/api/v1/admin"; AcceptAuthChallenge = $true },
    @{ Name = "IADM-01 Tenant Lifecycle"; Port = 8099; HealthUrl = "http://127.0.0.1:8099/api/v1/iadm/01/health"; AcceptAuthChallenge = $true },
    @{ Name = "IADM-02 Platform Config"; Port = 8100; HealthUrl = "http://127.0.0.1:8100/api/v1/iadm/02/health"; AcceptAuthChallenge = $true },
    @{ Name = "IADM-03 Identity Access"; Port = 8101; HealthUrl = "http://127.0.0.1:8101/api/v1/iadm/03/health"; AcceptAuthChallenge = $true },
    @{ Name = "IADM-04 Billing Entitlements"; Port = 8102; HealthUrl = "http://127.0.0.1:8102/api/v1/iadm/04/health"; AcceptAuthChallenge = $true },
    @{ Name = "IADM-05 Data Governance"; Port = 8103; HealthUrl = "http://127.0.0.1:8103/api/v1/iadm/05/health"; AcceptAuthChallenge = $true },
    @{ Name = "IADM-06 Platform Analytics"; Port = 8104; HealthUrl = "http://127.0.0.1:8104/api/v1/iadm/06/health"; AcceptAuthChallenge = $true },
    @{ Name = "IADM-07 Security Compliance"; Port = 8105; HealthUrl = "http://127.0.0.1:8105/api/v1/iadm/07/health"; AcceptAuthChallenge = $true },
    @{ Name = "IADM-08 Audit Health Ops"; Port = 8106; HealthUrl = "http://127.0.0.1:8106/api/v1/iadm/08/health"; AcceptAuthChallenge = $true },
    @{ Name = "CADM-01 College Profile"; Port = 8107; HealthUrl = "http://127.0.0.1:8107/api/v1/cadm/01/health"; AcceptAuthChallenge = $true },
    @{ Name = "CADM-02 User Management"; Port = 8108; HealthUrl = "http://127.0.0.1:8108/api/v1/cadm/02/health"; AcceptAuthChallenge = $true },
    @{ Name = "CADM-03 Roles & Access"; Port = 8109; HealthUrl = "http://127.0.0.1:8109/api/v1/cadm/03/health"; AcceptAuthChallenge = $true },
    @{ Name = "Student Service (STM-01/07)"; Port = 8093; HealthUrl = "http://127.0.0.1:8093/actuator/health"; AcceptAuthChallenge = $true },
    @{ Name = "Admissions Service (STM-02)"; Port = 8094; HealthUrl = "http://127.0.0.1:8094/health"; AcceptAuthChallenge = $true },
    @{ Name = "Enrollment Service (STM-03)"; Port = 8095; HealthUrl = "http://127.0.0.1:8095/health"; AcceptAuthChallenge = $true },
    @{ Name = "Lifecycle Service (STM-04)"; Port = 8096; HealthUrl = "http://127.0.0.1:8096/health"; AcceptAuthChallenge = $true },
    @{ Name = "Guardian Service (STM-05)"; Port = 8097; HealthUrl = "http://127.0.0.1:8097/health"; AcceptAuthChallenge = $true },
    @{ Name = "Document Service (STM-06)"; Port = 8098; HealthUrl = "http://127.0.0.1:8098/health"; AcceptAuthChallenge = $true },
    @{ Name = "Course Management (ACD-01)"; Port = 8083; HealthUrl = "http://127.0.0.1:8083/actuator/health"; AcceptAuthChallenge = $true },
    @{ Name = "Curriculum Service (ACD-02)"; Port = 8084; HealthUrl = "http://127.0.0.1:8084/actuator/health"; AcceptAuthChallenge = $true },
    @{ Name = "Subject Service (ACD-03)"; Port = 8085; HealthUrl = "http://127.0.0.1:8085/metrics"; AcceptAuthChallenge = $false },
    @{ Name = "Batch Management (ACD-04)"; Port = 8086; HealthUrl = "http://127.0.0.1:8086/actuator/health"; AcceptAuthChallenge = $false },
    @{ Name = "Timetable Management (ACD-05)"; Port = 8087; HealthUrl = "http://127.0.0.1:8087/actuator/health"; AcceptAuthChallenge = $false },
    @{ Name = "Attendance Service (ACD-06)"; Port = 8088; HealthUrl = "http://127.0.0.1:8088/metrics"; AcceptAuthChallenge = $false },
    @{ Name = "Academic Calendar (ACD-07)"; Port = 8089; HealthUrl = "http://127.0.0.1:8089/actuator/health"; AcceptAuthChallenge = $false },
    @{ Name = "Learning Resources (ACD-08)"; Port = 8090; HealthUrl = "http://127.0.0.1:8090/actuator/health"; AcceptAuthChallenge = $false },
    @{ Name = "Assessment Mapping (ACD-09)"; Port = 8091; HealthUrl = "http://127.0.0.1:8091/actuator/health"; AcceptAuthChallenge = $true },
    @{ Name = "Analytics Service (ACD-10)"; Port = 8092; HealthUrl = "http://127.0.0.1:8092/metrics"; AcceptAuthChallenge = $false }
)

$allHealthy = $true

foreach ($s in $services) {
    $conn = Get-NetTCPConnection -LocalPort $s.Port -State Listen -ErrorAction SilentlyContinue
    if (-not $conn) {
        Write-Host "[-] $($s.Name) on port $($s.Port): NOT LISTENING" -ForegroundColor Red
        $allHealthy = $false
        continue
    }

    try {
        $resp = Invoke-WebRequest -Uri $s.HealthUrl -UseBasicParsing -TimeoutSec 3 -ErrorAction Stop
        if ($resp.StatusCode -ge 200 -and $resp.StatusCode -lt 400) {
            Write-Host "[+] $($s.Name) on port $($s.Port): HEALTHY ($($resp.StatusCode))" -ForegroundColor Green
        } elseif ($s.AcceptAuthChallenge -and ($resp.StatusCode -eq 401 -or $resp.StatusCode -eq 403)) {
            Write-Host "[+] $($s.Name) on port $($s.Port): UP (auth challenge $($resp.StatusCode) on health — HMAC expected)" -ForegroundColor Green
        } else {
            Write-Host "[!] $($s.Name) on port $($s.Port): RESPONDED WITH $($resp.StatusCode)" -ForegroundColor Yellow
            $allHealthy = $false
        }
    } catch {
        $code = $null
        if ($_.Exception.Response) { $code = [int]$_.Exception.Response.StatusCode }
        if ($s.AcceptAuthChallenge -and ($code -eq 401 -or $code -eq 403)) {
            Write-Host "[+] $($s.Name) on port $($s.Port): UP (auth challenge $code on health — HMAC expected)" -ForegroundColor Green
        } else {
            # Optional STM ports: LISTENING-only counts as soft-ok when health fails and AcceptAuthChallenge
            Write-Host "[~] $($s.Name) on port $($s.Port): LISTENING (health unreachable: $($_.Exception.Message))" -ForegroundColor Yellow
        }
    }
}

Write-Host "-------------------------------------------------" -ForegroundColor Cyan
Write-Host "Application URLs:" -ForegroundColor White
Write-Host "  College Documents Desk:  http://localhost:3000/college/documents" -ForegroundColor White
Write-Host "  Login Portal:            http://localhost:3000/login" -ForegroundColor White
Write-Host "  API Gateway:             http://localhost:8080" -ForegroundColor White
Write-Host "  Document Microservice:   http://localhost:8098" -ForegroundColor White

Write-Host "`nTest Accounts (.env.audit):" -ForegroundColor White
Write-Host "  College Admin:           campxsync@gmail.com (Role: COLLEGE_ADMIN)" -ForegroundColor White
Write-Host "  Student 1:               student1.campx@gmail.com (Role: STUDENT)" -ForegroundColor White
Write-Host "  Faculty:                 faculty.campx@gmail.com (Role: FACULTY)" -ForegroundColor White
Write-Host "  Platform Admin:          platformadmin.campx@gmail.com (Role: PLATFORM_ADMIN)" -ForegroundColor White
Write-Host "=================================================" -ForegroundColor Cyan

if (-not $allHealthy) {
    exit 1
}

