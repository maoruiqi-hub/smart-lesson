# Windows launcher. No network request in Check mode.
[CmdletBinding()]
param([ValidateSet('Check','Start','Once')][string]$Mode='Check')
$ErrorActionPreference='Stop'
$oldKey=$env:GEMINI_API_KEY
Push-Location (Join-Path $PSScriptRoot '..')
try {
    if ([string]::IsNullOrWhiteSpace($env:GEMINI_API_KEY)) {
        $env:GEMINI_API_KEY=[Environment]::GetEnvironmentVariable('GEMINI_API_KEY','User')
    }
    if ($Mode -eq 'Start') {
        & .\mvnw.cmd '-Dspring-boot.run.profiles=gemini' spring-boot:run
        if ($LASTEXITCODE -ne 0) { throw 'Spring Boot stopped with an error.' }
        return
    }
    $jar='target/backend-0.0.1-SNAPSHOT.jar'
    $entry='com.smartcourse.backend.service.GeminiSmoke'
    if (!(Test-Path -LiteralPath $jar) -or !(Test-Path -LiteralPath 'target/test-classes/com/smartcourse/backend/service/GeminiSmoke.class')) {
        throw 'Run mvnw.cmd package first.'
    }
    $java=if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java.exe' } else { 'java.exe' }
    $options=@('-Djdk.httpclient.disableRetryConnect=true','-Djdk.httpclient.enableAllMethodRetry=false',
        '-Dloader.path=target/test-classes',"-Dloader.main=$entry",'-cp',$jar,'org.springframework.boot.loader.launch.PropertiesLauncher')
    if ([string]::IsNullOrWhiteSpace($env:GEMINI_API_KEY)) { throw 'GEMINI_API_KEY is missing.' }
    if ($Mode -eq 'Once') { $options+='--once' }
    else { Write-Output 'GEMINI_API_KEY available. Checking launcher only.' }
    & $java @options
    if ($LASTEXITCODE -ne 0) { throw 'Smoke did not pass. No retry.' }
} finally {
    $env:GEMINI_API_KEY=$oldKey
    Pop-Location
}
