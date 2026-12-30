# Windows PowerShell / PowerShell 7. Check is offline. Start never generates model requests itself.
[CmdletBinding()]
param([ValidateSet('Check','Start')][string]$Mode = 'Check')
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
$file = Join-Path $root 'config\.env.dify.dpapi'
$names = @('APP','KNOWLEDGE_GRAPH_WORKFLOW','COURSE_CATALOG_WORKFLOW','PAPER_GENERATE_WORKFLOW',
           'LEARNING_RECOMMENDATION_WORKFLOW','EXAM_GRADING_WORKFLOW','HOMEWORK_GRADING_WORKFLOW')
$previous = @{}
$keys = @{}
try {
    if (Test-Path -LiteralPath $file) {
        $protected = Get-Content -LiteralPath $file -Raw | ConvertFrom-Json
        foreach ($name in $names) {
            if ($protected.$name) {
                $secure = ConvertTo-SecureString $protected.$name
                $keys[$name] = [System.Net.NetworkCredential]::new('', $secure).Password
            }
        }
    }
    foreach ($name in $names) {
        $var = "SMART_COURSE_DIFY_" + $name + "_KEY"
        $previous[$var] = [Environment]::GetEnvironmentVariable($var, 'Process')
        if (!$keys[$name]) { $keys[$name] = $previous[$var] }
        Write-Output ($name + $(if ($keys[$name]) { ' ready' } else { ' missing' }))
    }
    if ($Mode -eq 'Check') { return }
    if ($names.Where({ !$keys[$_] }).Count -gt 0) { throw 'Missing Python course application keys.' }
    # A local config/application.properties may bind literal legacy keys. Use process-only
    # Spring property names as well as the application profile's placeholder names.
    $overrides = @{
        AI_PROVIDER = 'DIFY'
        SMART_COURSE_DIFY_BASE_URL = 'http://127.0.0.1/v1'
        DIFY_BASE_URL = 'http://127.0.0.1/v1'
        DIFY_BASEURL = 'http://127.0.0.1/v1'
        AI_GRADING_LEGACYDIFY = 'false'
        AI_GRADING_LEGACY_DIFY = 'false'
    }
    foreach ($name in $names) {
        $overrides["SMART_COURSE_DIFY_" + $name + "_KEY"] = $keys[$name]
        $property = if ($name -eq 'APP') { 'API_KEY' } else { $name + '_KEY' }
        $overrides["DIFY_" + $property] = $keys[$name]
        $overrides["DIFY_" + $property.Replace('_','')] = $keys[$name]
    }
    foreach ($variable in $overrides.Keys) {
        $previous[$variable] = [Environment]::GetEnvironmentVariable($variable, 'Process')
        [Environment]::SetEnvironmentVariable($variable, $overrides[$variable], 'Process')
    }
    Push-Location -LiteralPath $root
    try {
        & .\mvnw.cmd '-Dspring-boot.run.profiles=dify' spring-boot:run
        if ($LASTEXITCODE -ne 0) { throw 'Spring Boot stopped with an error.' }
    } finally { Pop-Location }
} finally {
    foreach ($name in $previous.Keys) {
        [Environment]::SetEnvironmentVariable($name, $previous[$name], 'Process')
    }
    if ($overrides) { $overrides.Clear() }
    $keys.Clear()
    $previous.Clear()
}
