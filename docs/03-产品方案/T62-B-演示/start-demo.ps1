# Backwards-compatible backend-only entry. For both services use node start-b.mjs.
$ErrorActionPreference = 'Stop'
$launcher = Join-Path $PSScriptRoot '../../../start-b.mjs'
node $launcher --backend-only
if ($LASTEXITCODE -ne 0) { throw "Study demo exited with code $LASTEXITCODE" }
