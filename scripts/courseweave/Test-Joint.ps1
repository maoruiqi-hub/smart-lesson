#requires -Version 7.0
<#
.SYNOPSIS
  针对性自检：解析脚本、仓库根、工具链、隔离演示库连通、端口、环境变量契约；-Live 时探测运行中的服务。
#>
[CmdletBinding()]
param(
    [string]$SmartLessonRoot,
    [string]$WenshuRoot,
    [string]$BindingsFile,
    [ValidateSet('Demo', 'ConfiguredDb')][string]$CampBackendMode = 'Demo',
    [string]$StateDir,
    [string]$MavenCmd,
    [string]$JavaCmd,
    [switch]$Live,
    [switch]$SkipDbCheck
)
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'JointCommon.ps1')
exit (Invoke-JointSelfTest -SmartLessonRootOverride $SmartLessonRoot -WenshuRootOverride $WenshuRoot -BindingsFile $BindingsFile -CampBackendMode $CampBackendMode -StateDirOverride $StateDir -MavenCmdOverride $MavenCmd -JavaCmdOverride $JavaCmd -Live:$Live -SkipDbCheck:$SkipDbCheck)
