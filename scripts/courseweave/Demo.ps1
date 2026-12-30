#requires -Version 7.0
[CmdletBinding()]
param(
    [ValidateSet('Start','Prepare','Password','Check','Stop')][string]$Action = 'Start',
    [string]$MavenCmd,
    [switch]$NoBrowser
)
$ErrorActionPreference = 'Stop'
if (!$IsWindows) { throw '此入口适用于 Windows PowerShell 7 (pwsh)。' }
$repo = (Resolve-Path "$PSScriptRoot/../..").Path
$homeDir = Join-Path $env:LOCALAPPDATA 'SmartLessonSingleDemo'
$state = Join-Path $homeDir 'state'
$compose = "$PSScriptRoot/demo.compose.yml"
$secrets = "$homeDir/credentials.xml"

function Read-DemoSecret([SecureString]$Value) {
    ConvertFrom-SecureString -SecureString $Value -AsPlainText
}
function New-DemoSecret {
    $bytes = [byte[]]::new(24)
    [Security.Cryptography.RandomNumberGenerator]::Fill($bytes)
    ConvertTo-SecureString ([Convert]::ToBase64String($bytes)) -AsPlainText -Force
}
function Assert-DemoCommand([string]$Step) {
    if ($LASTEXITCODE -ne 0) { throw "$Step 失败，退出码 $LASTEXITCODE" }
}

if ($Action -eq 'Password') {
    if (!(Test-Path $secrets)) { throw '先执行 Demo.ps1 Prepare 或 Start。' }
    $keys = Import-Clixml -LiteralPath $secrets
    Read-DemoSecret $keys.Login | Set-Clipboard
    Write-Host '演示密码已复制到剪贴板。'
    return
}
if ($Action -eq 'Stop') {
    & "$PSScriptRoot/Stop-Joint.ps1" -StateDir $state
    Assert-DemoCommand '停止应用'
    if (Test-Path $secrets) {
        # stop 不需要实际密码，避免给子进程传递凭据。
        $env:SMART_COURSE_DB_PASSWORD = 'unused'
        $env:LESSON_DEMO_ROOT = 'unused'
        docker compose -p smart-lesson-single-demo -f $compose stop
        Assert-DemoCommand '停止演示库'
    }
    return
}

. "$PSScriptRoot/JointCommon.ps1"
$maven = (Resolve-CampMaven -Override $MavenCmd -SmartLessonRoot $repo).Path
$options = @{
    SmartLessonRoot = $repo
    BindingsFile = "$PSScriptRoot/demo.bindings.json"
    StateDir = $state
    MavenCmd = $maven
}
if ($Action -in 'Start','Prepare') {
    & "$PSScriptRoot/Test-Bundled.ps1"
    docker info --format '{{.ServerVersion}}'
    Assert-DemoCommand '连接 Docker Desktop'
    New-Item -ItemType Directory -Path $homeDir -Force | Out-Null
    foreach ($app in @('frontend','courseweave/joint/frontend')) {
        Push-Location "$repo/$app"
        try {
            $lock = (Get-FileHash package-lock.json).Hash
            $stamp = 'node_modules/.smart-lesson-lock'
            if (!(Test-Path $stamp) -or (Get-Content $stamp -Raw).Trim() -ne $lock) {
                npm.cmd ci --no-audit --no-fund
                Assert-DemoCommand "安装 $app"
                Set-Content $stamp $lock
            }
        } finally { Pop-Location }
    }
    $python = "$homeDir/venv/Scripts/python.exe"
    if (!(Test-Path $python)) {
        py -3 -m venv "$homeDir/venv"
        Assert-DemoCommand '创建演示环境'
    }
    & $python -c 'import pymysql,bcrypt,cryptography' 2>$null
    if ($LASTEXITCODE -ne 0) {
        & $python -m pip install 'PyMySQL[rsa]>=1.1,<2' 'bcrypt>=4,<6'
        Assert-DemoCommand '安装数据库依赖'
    }
    if (!(Test-Path $secrets)) {
        @{Login=New-DemoSecret; App=New-DemoSecret; Root=New-DemoSecret} | Export-Clixml -Path $secrets -NoClobber
    }
}
$keys = Import-Clixml -LiteralPath $secrets
$env:SMART_COURSE_DB_PASSWORD = Read-DemoSecret $keys.App
$env:SMART_COURSE_DB_USERNAME = 'lesson_app'
$env:SMART_COURSE_DB_URL = 'jdbc:mysql://127.0.0.1:13307/smart_lesson_demo?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true'
$env:SMART_COURSE_CATALOG_EDITORS = '41001'
if ($Action -eq 'Check') {
    & "$PSScriptRoot/Test-Joint.ps1" @options -Live
    exit $LASTEXITCODE
}
try {
    $env:LESSON_DEMO_ROOT = Read-DemoSecret $keys.Root
    docker compose -p smart-lesson-single-demo -f $compose up -d --wait --wait-timeout 150
    Assert-DemoCommand '启动本机 MySQL 8.4'
    Remove-Item Env:LESSON_DEMO_ROOT
    $env:LESSON_DEMO_LOGIN = Read-DemoSecret $keys.Login
    & $python -B "$PSScriptRoot/seed-demo.py"
    Assert-DemoCommand '初始化合成演示数据'
} finally {
    Remove-Item Env:LESSON_DEMO_LOGIN,Env:LESSON_DEMO_ROOT -ErrorAction SilentlyContinue
}
Write-Host '学生 demo01，教师 demoTeacher。另开终端执行 pwsh -File scripts/courseweave/Demo.ps1 Password 复制密码。'
if ($Action -eq 'Prepare') { return }
& "$PSScriptRoot/Start-Joint.ps1" @options -NoBrowser:$NoBrowser
exit $LASTEXITCODE
