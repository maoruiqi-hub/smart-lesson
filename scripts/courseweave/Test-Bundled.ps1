#requires -Version 7.0
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot/JointCommon.ps1"
$repo = (Resolve-Path "$PSScriptRoot/../..").Path
$expected = (Resolve-Path "$repo/courseweave/joint").Path
if ((Resolve-WenshuRoot '' $repo) -ne $expected) { throw '默认启动没有选用本仓库的文枢' }
if ((Resolve-WenshuRoot $expected $null) -ne $expected) { throw '显式指定文枢根目录失败' }
foreach ($file in @('backend/config/application-defaults.properties.example','delivery/database/accounts.json',
                     'delivery/database/init.py','frontend/package-lock.json','backend/.mvn/wrapper/maven-wrapper.properties')) {
    if (!(Test-Path -LiteralPath "$expected/$file" -PathType Leaf)) { throw "缺少 $file" }
}
Write-Host 'PASS 文枢源码、配置模板、演示库及默认查找路径'
