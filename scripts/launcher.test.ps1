#Requires -Version 5.1
# 使用独立进程和临时端口验证启动探测及进程树清理。
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\backend-supervisor.ps1" -StartupTimeoutSeconds 3 -HttpTimeoutSeconds 1
. "$PSScriptRoot\launcher.ps1"

$listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, 0)
$listener.Start()
$testPort = $listener.LocalEndpoint.Port
$listener.Stop()
$script:Port = $testPort
$server = Start-Process cmd.exe -ArgumentList "/d /c node -e ""require('http').createServer((req,res)=>res.end(JSON.stringify({data:{ready:true}}))).listen($testPort)""" -WindowStyle Hidden -PassThru
try {
    Wait-LauncherReady -FrontendPort $testPort -FrontendProcess $server
    $child = Get-CimInstance Win32_Process -Filter "ParentProcessId=$($server.Id) AND Name='node.exe'"
    if (!$child) { throw 'Missing test child process' }
    Stop-LauncherProcess $server
    if (Get-Process -Id $child.ProcessId -ErrorAction SilentlyContinue) { throw 'Child survived shutdown' }
    try {
        Wait-LauncherReady -FrontendPort $testPort -FrontendProcess $server
        throw 'Accepted an exited frontend'
    } catch {
        if ($_.Exception.Message -notlike '*frontend exited*') { throw }
    }
    try {
        Wait-LauncherReady -FrontendPort $testPort
        throw 'Accepted a closed port'
    } catch {
        if ($_.Exception.Message -notlike '*timed out*') { throw }
    }
    Write-Host 'Launcher checks passed'
} finally {
    if (!$server.HasExited) { Stop-LauncherProcess $server }
}
