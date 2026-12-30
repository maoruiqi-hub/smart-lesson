#requires -Version 7.0
[CmdletBinding()]
param(
    [string]$SmartLessonRoot,
    [string]$WenshuRoot,
    [Parameter(Mandatory = $true)][string]$BindingsFile,
    [ValidateSet("Demo", "ConfiguredDb")][string]$CampBackendMode = "Demo",
    [string]$StateDir,
    [string]$MavenCmd,
    [string]$JavaCmd,
    [int]$TimeoutSeconds = 600,
    [switch]$NoBrowser,
    [switch]$DryRun
)
Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "JointCommon.ps1")
exit (Invoke-JointStart -SmartLessonRoot $SmartLessonRoot -WenshuRoot $WenshuRoot -BindingsFile $BindingsFile -CampBackendMode $CampBackendMode -StateDir $StateDir -MavenCmd $MavenCmd -JavaCmd $JavaCmd -TimeoutSeconds $TimeoutSeconds -NoBrowser:$NoBrowser -DryRun:$DryRun)
