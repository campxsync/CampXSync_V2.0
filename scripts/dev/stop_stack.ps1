# scripts/dev/stop_stack.ps1
$ErrorActionPreference = "SilentlyContinue"

Write-Host "Stopping CampXSync stack services..." -ForegroundColor Yellow

# 1) Stop start_stack.ps1 FIRST — it is a supervisor that respawns killed services.
$stackSupervisors = @(Get-CimInstance Win32_Process -ErrorAction SilentlyContinue |
    Where-Object { $_.CommandLine -and $_.CommandLine -match 'start_stack\.ps1' })
foreach ($proc in $stackSupervisors) {
    Write-Host "Stopping start_stack.ps1 supervisor (PID $($proc.ProcessId)) first so services cannot respawn..." -ForegroundColor Cyan
    Stop-Process -Id $proc.ProcessId -Force -ErrorAction SilentlyContinue
}
if ($stackSupervisors.Count -gt 0) {
    Start-Sleep -Seconds 1
}

# 2) Kill listeners on stack ports (gateway, frontend, IADM/CADM/STM/ACD peers).
$targetPorts = @(8080, 8098, 8099, 8100, 8101, 8102, 8103, 8104, 8105, 8106, 8107, 8108, 8109, 8110, 8111, 8112, 8113, 8114, 3000) + (8081..8097)

foreach ($port in $targetPorts) {
    $conns = Get-NetTCPConnection -LocalPort $port -ErrorAction SilentlyContinue
    if ($conns) {
        $pids = $conns | Select-Object -ExpandProperty OwningProcess -Unique
        foreach ($procId in $pids) {
            $p = Get-Process -Id $procId -ErrorAction SilentlyContinue
            if ($p) {
                Write-Host "Killing process $($p.ProcessName) (PID $procId) on port $port" -ForegroundColor DarkGray
                Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue
            }
        }
    }
}

# 3) Sweep any CampX JVMs / Next.js that lost their port binding but are still alive.
Get-CimInstance Win32_Process -Filter "Name='java.exe'" -ErrorAction SilentlyContinue | ForEach-Object {
    if ($_.CommandLine -and $_.CommandLine -match 'campx\.persistence|com\.campx') {
        Write-Host "Killing leftover CampX java (PID $($_.ProcessId))" -ForegroundColor DarkGray
        Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue
    }
}
Get-CimInstance Win32_Process -Filter "Name='node.exe'" -ErrorAction SilentlyContinue | ForEach-Object {
    if ($_.CommandLine -and $_.CommandLine -match 'next dev|CampXSync_V2\.0\\frontend|start-server\.js') {
        Write-Host "Killing leftover Next.js node (PID $($_.ProcessId))" -ForegroundColor DarkGray
        Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue
    }
}

Start-Sleep -Seconds 1
Write-Host "CampXSync services stopped." -ForegroundColor Green
