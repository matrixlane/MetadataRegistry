#Requires -Version 5.1
# 先点加载 backend-supervisor.ps1，复用其就绪探针和进程归属校验。
function Stop-LauncherProcess([Diagnostics.Process]$Process) {
    if ($null -eq $Process -or $Process.HasExited) { return }
    Stop-OwnedProcessTree ([pscustomobject]@{
        pid = $Process.Id
        startedAt = $Process.StartTime.ToUniversalTime().ToString('o')
        processName = $Process.ProcessName
        image = $Process.Path
    })
}

function Wait-LauncherReady(
    [ValidateRange(1,65535)][int]$FrontendPort,
    [Diagnostics.Process]$FrontendProcess,
    [Diagnostics.Process]$Backend
) {
    $deadline = [DateTimeOffset]::UtcNow.AddSeconds($script:StartupTimeoutSeconds)
    $url = "http://localhost:$FrontendPort/@vite/client"
    do {
        if ($FrontendProcess -and $FrontendProcess.HasExited) {
            throw "Frontend exited before startup completed."
        }
        if ($Backend -and $Backend.HasExited) {
            throw "Backend exited before startup completed."
        }
        $frontendReady = $false
        try {
            $response = Invoke-WebRequest -UseBasicParsing -Uri $url -TimeoutSec $script:HttpTimeoutSeconds
            $frontendReady = $response.StatusCode -eq 200
        } catch {
            # Vite 可能仍在绑定端口。
        }
        if ($frontendReady -and (Get-StartupReady)) { return }
        Start-Sleep -Milliseconds 500
    } while ([DateTimeOffset]::UtcNow -lt $deadline)
    throw "Startup timed out. Check frontend :$FrontendPort and backend :$script:Port/api/v1/startup/status."
}

function Start-LauncherFrontend([int]$FrontendPort, [switch]$Reuse) {
    Initialize-SupervisorPaths
    if ($Reuse) {
        Wait-LauncherReady -FrontendPort $FrontendPort
        return
    }
    $frontend = Start-Process cmd.exe -ArgumentList "/d /c npm run dev -- --port $FrontendPort --strictPort" -WorkingDirectory (Join-Path $script:ProjectRoot 'metadata-registry-ui') -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $script:LogDirectory 'frontend-stdout.log') -RedirectStandardError (Join-Path $script:LogDirectory 'frontend-stderr.log')
    try {
        Write-ProcessRecord -Process $frontend -Path $script:FrontendPidPath
    } catch {
        Stop-LauncherProcess $frontend
        throw
    }
    # 后端初始化失败时保留已托管的前端，供用户打开失败面板重试。
    Wait-LauncherReady -FrontendPort $FrontendPort -FrontendProcess $frontend
}
