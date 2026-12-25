#requires -Version 7.0
# Launch the demo and a local llama.cpp server with a temporary key.
param(
    [Parameter(Mandatory)][string]$Server,
    [Parameter(Mandatory)][string]$Model,
    [ValidateRange(1,65535)][int]$Port=8086,
    [ValidateRange(1,65535)][int]$ModelPort=8189,
    [int]$GpuLayers=99,
    [switch]$MultiCourse
)
$ErrorActionPreference = 'Stop'
$serverFile = (Resolve-Path -LiteralPath $Server).Path
$modelFile = (Resolve-Path -LiteralPath $Model).Path
if ($Port -eq $ModelPort) { throw 'Use separate ports for the classroom and model.' }
foreach ($p in $Port,$ModelPort) {
    if ([Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners().Port -contains $p) {
        throw "Port $p is occupied. Choose an unused port."
    }
}
$oldKey = $env:LESSON_LOCAL_MODEL_KEY
$oldLlamaKey = $env:LLAMA_API_KEY
$engine = $null
try {
    $env:LESSON_LOCAL_MODEL_KEY = [guid]::NewGuid().ToString('N')
    $env:LLAMA_API_KEY = $env:LESSON_LOCAL_MODEL_KEY
    $engine = Start-Process -WindowStyle Hidden -FilePath $serverFile -WorkingDirectory (Split-Path $serverFile) `
        -ArgumentList "-m `"$modelFile`" --host 127.0.0.1 --port $ModelPort -ngl $GpuLayers -c 6144 -np 1 --alias camp-tutor --no-ui" -PassThru
    $env:LLAMA_API_KEY = $oldLlamaKey
    $ready = $false
    for ($i = 0; $i -lt 100; $i++) {
        if ($engine.HasExited) { throw 'The local model process stopped during startup.' }
        try {
            $health = Invoke-RestMethod "http://127.0.0.1:$ModelPort/health" -TimeoutSec 2 -NoProxy `
                -Headers @{ Authorization = "Bearer $env:LESSON_LOCAL_MODEL_KEY" }
            if ($health.status -eq 'ok') { $ready=$true; break }
        } catch { Start-Sleep -Milliseconds 650 }
    }
    if (!$ready) { throw 'The local model did not become ready.' }
    Write-Host "Local tutor ready on 127.0.0.1:$ModelPort, process $($engine.Id)."
    & (Join-Path $PSScriptRoot 'start-demo.ps1') -Port $Port -LocalModelPort $ModelPort -MultiCourse:$MultiCourse
} finally {
    if ($engine -and !$engine.HasExited) { Stop-Process -InputObject $engine }
    $env:LLAMA_API_KEY = $oldLlamaKey
    $env:LESSON_LOCAL_MODEL_KEY = $oldKey
}
