#Requires -Version 5.1
$Host.UI.RawUI.WindowTitle = "MetadataRegistry Launcher"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $root

Write-Host "==========================================" -ForegroundColor Cyan
Write-Host "   MetadataRegistry Startup" -ForegroundColor Cyan
Write-Host "==========================================" -ForegroundColor Cyan
Write-Host ""

$jarPath = Join-Path $root "metadata-registry-web\target\metadata-registry-web-0.1.0-SNAPSHOT.jar"
if (-not (Test-Path $jarPath)) {
    Write-Host "[INFO] Backend JAR not found, building now..." -ForegroundColor Yellow
    & "$root\mvnw.cmd" clean package -DskipTests
    if ($LASTEXITCODE -ne 0) {
        Write-Host "[ERROR] Build failed!" -ForegroundColor Red
        Read-Host "Press Enter to exit"
        exit 1
    }
}

$backendPort = if ($env:MDR_BACKEND_PORT) { [int]$env:MDR_BACKEND_PORT } elseif ($env:SERVER_PORT) { [int]$env:SERVER_PORT } else { 18001 }
$frontendPort = if ($env:MDR_FRONTEND_PORT) { [int]$env:MDR_FRONTEND_PORT } else { 18101 }
. "$root\scripts\backend-supervisor.ps1" -Port $backendPort -JarPath $jarPath
. "$root\scripts\launcher.ps1"

$logs = Join-Path $root 'logs'
[IO.Directory]::CreateDirectory($logs) | Out-Null
$backendProc = $frontendProc = $null
try {
    Write-Host "Starting services. Logs: $logs"
    $backendProc = Start-Process java.exe -ArgumentList "-jar ""$jarPath"" --spring.profiles.active=personal --server.port=$backendPort" -WorkingDirectory $root -WindowStyle Hidden -PassThru -RedirectStandardOutput "$logs\run-backend.log" -RedirectStandardError "$logs\run-backend-error.log"
    $frontendProc = Start-Process cmd.exe -ArgumentList "/d /c npm run dev -- --port $frontendPort --strictPort" -WorkingDirectory "$root\metadata-registry-ui" -WindowStyle Hidden -PassThru -RedirectStandardOutput "$logs\run-frontend.log" -RedirectStandardError "$logs\run-frontend-error.log"
    Wait-LauncherReady -FrontendPort $frontendPort -FrontendProcess $frontendProc -Backend $backendProc
    Write-Host "Backend:  http://localhost:$backendPort"
    Write-Host "Frontend: http://localhost:$frontendPort"
    Write-Host "Swagger:  http://localhost:$backendPort/swagger-ui.html"
    Write-Host "Press Enter to stop all services..."
    [void][System.Console]::ReadLine()
} finally {
    try {
        Stop-LauncherProcess $frontendProc
    } finally {
        Stop-LauncherProcess $backendProc
    }
}
