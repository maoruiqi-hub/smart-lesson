# Run from PowerShell 7. This script starts an isolated local demonstration.
param([int]$Port=8081)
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
$env:AGENTIC_MODE='mock'
$env:PERFORMANCE_INDEXES_ENABLED='false'
$env:T62_CURRICULUM_URL=''
$env:SPRING_APPLICATION_JSON = (@{
    server=@{address='127.0.0.1';port=$Port}
    spring=@{
        devtools=@{restart=@{enabled=$false}}
        h2=@{console=@{enabled=$false}}
        datasource=@{url='jdbc:h2:mem:study_demo;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1';'driver-class-name'='org.h2.Driver';username='sa';password=''}
        sql=@{init=@{encoding='UTF-8';mode='always';'schema-locations'='file:./target/study-h2.sql,classpath:migration-t62-a.sql,classpath:migration-t62-b.sql,classpath:migration-t62-c.sql';'data-locations'='file:./src/test/resources/study-demo.sql,file:./src/test/resources/tower-demo.sql'}}
    }
} | ConvertTo-Json -Depth 6 -Compress)
Push-Location $backend
try { mvn.cmd -B -ntp spring-boot:run } finally { Pop-Location }
