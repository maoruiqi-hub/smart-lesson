# Windows PowerShell / PowerShell 7. No changes to the platform provider or other AI scenes.
[CmdletBinding()]
param(
    [ValidateSet('Check','Start')][string]$Mode = 'Check',
    [string]$KeyFile = (Join-Path $env:LOCALAPPDATA 'CourseWeave\Joint\assessment.dpapi'),
    [string]$Jar
)
$ErrorActionPreference = 'Stop'
$names = [ordered]@{
    PAPER = 'PAPER_GENERATE_WORKFLOW'
    HOMEWORK = 'HOMEWORK_GRADING_WORKFLOW'
    EXAM = 'EXAM_GRADING_WORKFLOW'
    RECOMMENDATION = 'LEARNING_RECOMMENDATION_WORKFLOW'
}
$bindings = Get-Content -LiteralPath $KeyFile -Raw | ConvertFrom-Json
$previous = @{}
try {
    foreach ($scene in $names.Keys) {
        $item = $names[$scene]
        if (!$bindings.$item) { throw "Missing binding for $scene." }
        $variable = "WENSHU_ASSESSMENT_DIFY_" + $scene + "_KEY"
        $previous[$variable] = [Environment]::GetEnvironmentVariable($variable, 'Process')
        $secure = ConvertTo-SecureString $bindings.$item
        try {
            if (!$secure.Length) { throw "Empty binding for $scene." }
            if ($Mode -eq 'Start') {
                [Environment]::SetEnvironmentVariable($variable, [Net.NetworkCredential]::new('', $secure).Password, 'Process')
            }
        } finally { $secure.Dispose() }
        Write-Output "$scene binding readable"
    }
    if ($Mode -eq 'Check') { return }
    if ($env:WENSHU_AI_PROVIDER -eq 'off' -or $env:AI_ENABLED -eq 'false') {
        throw 'AI is disabled by the backend operator.'
    }
    $previous['WENSHU_ASSESSMENT_DIFY_URL'] = $env:WENSHU_ASSESSMENT_DIFY_URL
    $env:WENSHU_ASSESSMENT_DIFY_URL = 'http://127.0.0.1/v1'
    if ($Jar) {
        # Preserve the deployment working directory for external configuration and uploads.
        $java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\java.exe' } else { 'java.exe' }
        & $java '-Dfile.encoding=UTF-8' -jar (Resolve-Path -LiteralPath $Jar).Path
    } else {
        Push-Location -LiteralPath (Join-Path $PSScriptRoot '..')
        try { & .\mvnw.cmd spring-boot:run } finally { Pop-Location }
    }
    if ($LASTEXITCODE -ne 0) { throw 'Backend stopped with an error.' }
} finally {
    foreach ($name in $previous.Keys) {
        [Environment]::SetEnvironmentVariable($name, $previous[$name], 'Process')
    }
    $previous.Clear()
}
