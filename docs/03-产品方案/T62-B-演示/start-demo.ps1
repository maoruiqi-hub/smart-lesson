# Run from PowerShell 7. This script starts an isolated local demonstration.
param([int]$Port=8081, [ValidateRange(0,65535)][int]$LocalModelPort=0, [switch]$MultiCourse)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '../../..')).Path
$backend = Join-Path $root 'backend'
$target = Join-Path $backend 'target'
New-Item -ItemType Directory -Path $target -Force | Out-Null
$schema = Get-Content -Raw -LiteralPath (Join-Path $backend 'src/main/resources/schema-kingbase.sql') -Encoding UTF8
$schema = $schema -replace 'PRIMARY KEY DEFAULT (CAST\(nextval\([^\n]+? AS VARCHAR\(64\)\))', 'DEFAULT $1 PRIMARY KEY'
$schema = $schema -replace '(?is)CREATE UNIQUE INDEX IF NOT EXISTS [^;]+?\sWHERE status = ''(?:published|active)'';', ''
[IO.File]::WriteAllText((Join-Path $target 'study-h2.sql'), $schema)
foreach ($folder in 'resource/study-demo','private-resource/study-demo') {
    $dest = Join-Path $root $folder
    New-Item -ItemType Directory -Path $dest -Force | Out-Null
    foreach ($file in 'notes.txt','slice.mp4') {
        $path = Join-Path $dest $file
        $source = Join-Path $PSScriptRoot $file
        if (Test-Path -LiteralPath $path) {
            if ((Get-FileHash -LiteralPath $path).Hash -ne (Get-FileHash -LiteralPath $source).Hash) { throw "Existing demo file differs: $path" }
        } else { Copy-Item -LiteralPath $source -Destination $path }
    }
}
$env:JAVA_TOOL_OPTIONS='-Dfile.encoding=UTF-8 -Dspring.devtools.restart.enabled=false'
$env:AGENTIC_MODE = if ($LocalModelPort) { 'local' } else { 'mock' }
if ($LocalModelPort) {
    $env:AGENTIC_LOCAL_PORT = [string]$LocalModelPort
    $env:GUIDE_MODEL_TIMEOUT_MS = '15000'
    # Goal planning, radar coaching and the tower tutor share this local provider.
    $env:AI_API_BASE_URL = "http://127.0.0.1:$LocalModelPort/v1"
    $env:AI_API_KEY = $env:LESSON_LOCAL_MODEL_KEY
    $env:AI_MODEL = 'camp-tutor'
}
$env:PERFORMANCE_INDEXES_ENABLED='false'
$env:T62_CURRICULUM_URL=''
$env:GUIDE_ASSESSMENT_MODE='local'
$fixtures = 'file:./src/test/resources/study-demo.sql,file:./src/test/resources/tower-demo.sql,file:./src/test/resources/atlas-demo.sql'
if ($MultiCourse) { $fixtures += ',file:./src/test/resources/second-course-demo.sql' }
$env:SPRING_APPLICATION_JSON = (@{
    agentic=@{mode=$env:AGENTIC_MODE;'local-port'=$LocalModelPort;'base-url'="http://127.0.0.1:$LocalModelPort"}
    server=@{address='127.0.0.1';port=$Port}
    spring=@{
        devtools=@{restart=@{enabled=$false}}
        h2=@{console=@{enabled=$false}}
        datasource=@{url='jdbc:h2:mem:study_demo;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1';'driver-class-name'='org.h2.Driver';username='sa';password=''}
        sql=@{init=@{encoding='UTF-8';mode='always';'schema-locations'='file:./target/study-h2.sql,classpath:migration-t62-a.sql,classpath:migration-t62-b.sql,classpath:migration-t62-c.sql';'data-locations'=$fixtures}}
    }
} | ConvertTo-Json -Depth 6 -Compress)
Push-Location $backend
try { mvn.cmd -B -ntp spring-boot:run } finally { Pop-Location }
