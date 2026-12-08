# Minimal Wave A desk stack: gateway + course + subject + frontend
# Avoids full start_stack.ps1 RAM budget for headed demos.
$ErrorActionPreference = "Stop"
$baseDir = "D:\CampXSync\CampXSync_V2.0"
$logDir = "$baseDir\docs\latency-audit\logs"
if (-not (Test-Path $logDir)) { New-Item -ItemType Directory -Path $logDir -Force | Out-Null }

$env:Path = "C:\Java\jdk\bin;C:\Program Files\nodejs;" + $env:Path

function Stop-Port([int]$Port) {
    $conns = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
    if ($conns) {
        $conns | Select-Object -ExpandProperty OwningProcess -Unique | ForEach-Object {
            Stop-Process -Id $_ -Force -ErrorAction SilentlyContinue
        }
    }
}

function Wait-Port([int]$Port, [int]$TimeoutSec = 90) {
    $deadline = (Get-Date).AddSeconds($TimeoutSec)
    while ((Get-Date) -lt $deadline) {
        $c = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
        if ($c) { return $true }
        Start-Sleep -Seconds 2
    }
    return $false
}

Write-Host "=== Wave A lean desk stack ===" -ForegroundColor Cyan
foreach ($p in @(8080, 8083, 8085, 3000)) { Stop-Port $p }
Start-Sleep -Seconds 1

# Course 8083
$crsDir = "$baseDir\services\academic-services\course-management-service"
if (-not (Test-Path "$crsDir\classpath.txt")) { throw "Missing course classpath.txt - build course-management-service first" }
$crsCp = (Get-Content "$crsDir\classpath.txt" -Raw).Trim()
Start-Process -FilePath "java" -ArgumentList @(
    "-Xms32m","-Xmx128m",
    "-Dcampx.persistence.mode=postgres",
    "-Dcampx.internal.auth.enabled=true",
    "-cp", "target\classes;$crsCp",
    "com.campx.academic.course.CourseManagementApplication", "8083"
) -WorkingDirectory $crsDir -RedirectStandardOutput "$logDir\wave-a-course.log" -RedirectStandardError "$logDir\wave-a-course.err" -WindowStyle Minimized | Out-Null
Write-Host "Course launched on 8083" -ForegroundColor DarkGray

# Subject 8085
$subjDir = "$baseDir\services\academic-services\subject-management-service"
if (-not (Test-Path "$subjDir\classpath.txt")) { throw "Missing subject classpath.txt - build subject-management-service first" }
$subjCp = (Get-Content "$subjDir\classpath.txt" -Raw).Trim()
Start-Process -FilePath "java" -ArgumentList @(
    "-Xms32m","-Xmx128m",
    "-Dcampx.persistence.mode=postgres",
    "-Dcampx.internal.auth.enabled=true",
    "-cp", "target\classes;$subjCp",
    "com.campx.academic.subject.SubjectManagementApplication", "8085"
) -WorkingDirectory $subjDir -RedirectStandardOutput "$logDir\wave-a-subject.log" -RedirectStandardError "$logDir\wave-a-subject.err" -WindowStyle Minimized | Out-Null
Write-Host "Subject launched on 8085" -ForegroundColor DarkGray

# Gateway 8080
$gwDir = "$baseDir\api-gateway"
if (-not (Test-Path "$gwDir\classpath.txt")) { throw "Missing api-gateway classpath.txt" }
$gwCp = (Get-Content "$gwDir\classpath.txt" -Raw).Trim()
Start-Process -FilePath "java" -ArgumentList @(
    "-Xms64m","-Xmx192m",
    "-Dcampx.persistence.mode=postgres",
    "-Dcampx.internal.auth.enabled=true",
    "-Dcampx.gateway.connect.timeout.local.ms=3000",
    "-cp", "target\classes;$gwCp",
    "com.campx.gateway.ApiGatewayApplication", "8080"
) -WorkingDirectory $gwDir -RedirectStandardOutput "$logDir\wave-a-gateway.log" -RedirectStandardError "$logDir\wave-a-gateway.err" -WindowStyle Minimized | Out-Null
Write-Host "Gateway launched on 8080" -ForegroundColor DarkGray

# Frontend 3000
$feDir = "$baseDir\frontend"
Start-Process -FilePath "node.exe" -ArgumentList @("node_modules\next\dist\bin\next","dev","-p","3000") `
    -WorkingDirectory $feDir `
    -RedirectStandardOutput "$logDir\wave-a-frontend.log" `
    -RedirectStandardError "$logDir\wave-a-frontend.err" `
    -WindowStyle Minimized | Out-Null
Write-Host "Frontend launched on 3000" -ForegroundColor DarkGray

$ok = $true
foreach ($pair in @(@{p=8083;n='Course'},@{p=8085;n='Subject'},@{p=8080;n='Gateway'},@{p=3000;n='Frontend'})) {
    if (Wait-Port $pair.p 120) {
        Write-Host ("[+] {0} ({1}) LISTENING" -f $pair.n, $pair.p) -ForegroundColor Green
    } else {
        Write-Host ("[-] {0} ({1}) NOT UP" -f $pair.n, $pair.p) -ForegroundColor Red
        $ok = $false
    }
}
if (-not $ok) { exit 1 }
Write-Host "Wave A lean stack ready." -ForegroundColor Green
