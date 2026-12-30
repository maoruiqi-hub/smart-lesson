#requires -Version 7.0
<#
.SYNOPSIS
  停止由 Start-Joint.ps1 启动的文枢与星火营地联合服务。
.DESCRIPTION
  只结束 joint-state.json 中记录且 PID、创建时间、根进程命令行标记均匹配的进程树；
  PID 复用或非本次启动的进程只会报告并跳过，不会误杀。
#>
[CmdletBinding()]
param(
    [string]$StateDir,
    [switch]$DryRun
)
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'JointCommon.ps1')

$mutex = $null
$exitCode = 0
try {
    $stateDirResolved = Resolve-StateDir $StateDir
    $mutex = Enter-JointLock $stateDirResolved
    $state = Read-JointState $stateDirResolved
    if ($null -eq $state) {
        Write-JointStep "未找到联合启动状态文件（$(Get-StateFilePath $stateDirResolved)）。当前没有由本脚本启动的服务需要停止。"
        exit 0
    }

    $services = @($state.services)
    if ($services.Count -eq 0) {
        Write-JointStep '状态文件中没有记录任何服务。'
        if (-not $DryRun) { Remove-JointState $stateDirResolved }
        exit 0
    }

    $allFailed = [System.Collections.Generic.List[object]]::new()
    $allSkips = [System.Collections.Generic.List[object]]::new()
    $stoppedCount = 0
    $plannedCount = 0
    $exitedCount = 0

    # 按启动顺序的逆序停止：营地前端 → 文枢前端 → 营地后端 → 文枢后端
    $orderedServices = @($services | Sort-Object -Property @{ Expression = { [int]$_.port }; Descending = $true })
    # 固定逆序：5173/3000 前端先于 8080/8081 后端
    $frontends = @($orderedServices | Where-Object { [int]$_.port -in @(3000, 5173) })
    $backends = @($orderedServices | Where-Object { [int]$_.port -in @(8080, 8081) } | Sort-Object -Property @{ Expression = { if ([int]$_.port -eq 8080) { 0 } else { 1 } }; Descending = $true })
    foreach ($svc in @($frontends + $backends)) {
        $title = if ($svc.PSObject.Properties['title']) { [string]$svc.title } else { [string]$svc.id }
        $result = Stop-JointServiceProcesses -Service $svc -DryRun:$DryRun
        foreach ($p in $result.Planned) {
            $plannedCount++
            Write-JointStep "[DryRun] 将停止 $title：PID $($p.ProcessId) $($p.Name)"
        }
        foreach ($p in $result.Stopped) {
            $stoppedCount++
            Write-JointOk "已停止 $title：PID $($p.ProcessId) $($p.Name)"
        }
        foreach ($p in $result.Skipped) {
            $allSkips.Add([pscustomobject]@{ Title = $title; ProcessId = $p.ProcessId; Name = $p.Name; Reason = $p.Reason })
        }
        foreach ($p in $result.Failed) {
            $allFailed.Add([pscustomobject]@{ Title = $title; ProcessId = $p.ProcessId; Name = $p.Name; Reason = $p.Reason })
        }
        $exitedCount += [int]$result.AlreadyExited
    }

    if ($DryRun) {
        Write-JointStep "DryRun 完成：计划停止 $plannedCount 个进程，未结束任何进程，未修改状态文件。"
        exit 0
    }

    foreach ($s in $allSkips) {
        Write-JointWarn "跳过非本次启动的进程：$($s.Title) PID $($s.ProcessId) $($s.Name)（$($s.Reason)）；未结束该进程。"
    }

    if ($allFailed.Count -gt 0) {
        foreach ($f in $allFailed) { Write-JointFail "无法停止 $($f.Title)：PID $($f.ProcessId) $($f.Name)（$($f.Reason)）" }
        Write-JointWarn "仍有本次启动的进程未能停止，已保留状态文件（$(Get-StateFilePath $stateDirResolved)）以便重试 Stop-Joint.ps1。"
        $exitCode = 1
    } else {
        Remove-JointState $stateDirResolved
        Write-JointOk "已停止本次启动的服务（实际结束 $stoppedCount 个进程，已退出 $exitedCount 个）。"
        foreach ($entry in $script:JointPorts.GetEnumerator()) {
            if (Test-TcpReachable -TargetHost $script:JointHost -Port ([int]$entry.Value) -TimeoutMs 400) {
                $owner = Get-PortOwnerProcess ([int]$entry.Value)
                $ownerText = if ($owner) { "（PID $($owner.ProcessId) $($owner.Name)）" } else { '' }
                Write-JointWarn "端口 $($entry.Value) 仍被其他进程占用$ownerText；它不是本次启动记录中的进程，脚本未结束它。"
            }
        }
    }
} catch {
    Write-JointFail $_.Exception.Message
    $exitCode = 1
} finally {
    Exit-JointLock $mutex
}
exit $exitCode
