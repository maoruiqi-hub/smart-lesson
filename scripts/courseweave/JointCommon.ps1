#requires -Version 7.0
# 任务 D：smart-lesson（工作目录 E:\lesson-joint-20261229-2155\D）Windows 联合启动公共函数与入口实现。
# 仅位于已授权的 scripts/courseweave/ 内，不修改业务端、其他工作树、数据库、全局配置或本机已有服务。

Set-StrictMode -Version Latest

$script:JointContractVersion = 1
$script:JointHost = '127.0.0.1'
$script:JointPorts = [ordered]@{
    WenshuBackend  = 8080
    CampBackend    = 8081
    WenshuFrontend = 5173
    CampFrontend   = 3000
}
$script:JointReadyUrls = [ordered]@{
    'wenshu-backend'  = 'http://127.0.0.1:8080/v3/api-docs'
    'camp-backend'    = 'http://127.0.0.1:8081/practical-training/'
    'wenshu-frontend' = 'http://127.0.0.1:5173/'
    'camp-frontend'   = 'http://127.0.0.1:3000/'
}
$script:JointServiceTitles = [ordered]@{
    'wenshu-backend'  = '文枢后端'
    'camp-backend'    = '营地后端'
    'wenshu-frontend' = '文枢前端'
    'camp-frontend'   = '营地前端'
}
$script:JointTicksTolerance = [TimeSpan]::FromSeconds(2).Ticks

function Write-JointStep([string]$Message) { Write-Host "[联合] $Message" }
function Write-JointOk([string]$Message) { Write-Host "[通过] $Message" -ForegroundColor Green }
function Write-JointWarn([string]$Message) { Write-Host "[提示] $Message" -ForegroundColor Yellow }
function Write-JointFail([string]$Message) { Write-Host "[失败] $Message" -ForegroundColor Red }

function Add-JointCheck {
    param(
        [System.Collections.Generic.List[object]]$Checks,
        [string]$Name,
        [ValidateSet('PASS', 'FAIL', 'WARN', 'SKIP', 'INFO')][string]$Status,
        [string]$Message
    )
    $Checks.Add([pscustomobject]@{ Name = $Name; Status = $Status; Message = $Message })
}

function Write-JointCheckReport {
    param([System.Collections.Generic.List[object]]$Checks, [switch]$OnlyProblems)
    foreach ($c in $Checks) {
        if ($OnlyProblems -and $c.Status -notin @('FAIL', 'WARN')) { continue }
        $line = "[{0}] {1}：{2}" -f $c.Status, $c.Name, $c.Message
        switch ($c.Status) {
            'PASS' { Write-Host $line -ForegroundColor Green }
            'FAIL' { Write-Host $line -ForegroundColor Red }
            'WARN' { Write-Host $line -ForegroundColor Yellow }
            default { Write-Host $line }
        }
    }
}

# ---------------------------------------------------------------- 路径与仓库

function Resolve-FullPath {
    param([string]$Path, [string]$BaseDir = (Get-Location).Path)
    if ([string]::IsNullOrWhiteSpace($Path)) { throw '路径不能为空。' }
    if ([IO.Path]::IsPathRooted($Path)) { return [IO.Path]::GetFullPath($Path) }
    return [IO.Path]::GetFullPath((Join-Path $BaseDir $Path))
}

function Test-SmartLessonRepo([string]$Root) {
    if ([string]::IsNullOrWhiteSpace($Root) -or -not (Test-Path -LiteralPath $Root -PathType Container)) { return $false }
    return (Test-Path -LiteralPath (Join-Path $Root 'backend/pom.xml') -PathType Leaf) -and
           (Test-Path -LiteralPath (Join-Path $Root 'frontend/package.json') -PathType Leaf)
}

function Test-WenshuRepo([string]$Root) {
    if ([string]::IsNullOrWhiteSpace($Root) -or -not (Test-Path -LiteralPath $Root -PathType Container)) { return $false }
    return (Test-Path -LiteralPath (Join-Path $Root 'backend/pom.xml') -PathType Leaf) -and
           (Test-Path -LiteralPath (Join-Path $Root 'backend/mvnw.cmd') -PathType Leaf) -and
           (Test-Path -LiteralPath (Join-Path $Root 'frontend/package.json') -PathType Leaf)
}

function Resolve-SmartLessonRoot([string]$Override) {
    if (-not [string]::IsNullOrWhiteSpace($Override)) {
        $root = Resolve-FullPath $Override
        if (-not (Test-SmartLessonRepo $root)) {
            throw "smart-lesson 根目录无效：$root（需要包含 backend/pom.xml 与 frontend/package.json）。"
        }
        return $root
    }
    $root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..'))
    if (-not (Test-SmartLessonRepo $root)) {
        throw "无法从脚本位置解析 smart-lesson 根目录：$root（需要包含 backend/pom.xml 与 frontend/package.json）。"
    }
    return $root
}

function Resolve-WenshuRoot([string]$Override, [string]$SmartLessonRoot) {
    if (-not [string]::IsNullOrWhiteSpace($Override)) {
        $root = Resolve-FullPath $Override
        if (-not (Test-WenshuRepo $root)) {
            throw "文枢根目录无效：$root（需要包含 backend/mvnw.cmd、backend/pom.xml 与 frontend/package.json）。"
        }
        return $root
    }
    $tried = [System.Collections.Generic.List[string]]::new()
    $candidates = [System.Collections.Generic.List[string]]::new()
    if (-not [string]::IsNullOrWhiteSpace($SmartLessonRoot)) {
        $candidates.Add((Join-Path $SmartLessonRoot 'courseweave\joint'))
    }
    $parent = if ([string]::IsNullOrWhiteSpace($SmartLessonRoot)) { '' } else { Split-Path -Parent $SmartLessonRoot }
    if (-not [string]::IsNullOrWhiteSpace($parent)) {
        $sibling = Join-Path $parent 'CourseWeave'
        $candidates.Add($sibling)
        $candidates.Add((Join-Path $sibling 'joint'))
    }
    $candidates.Add('E:\CourseWeave')
    $candidates.Add('E:\CourseWeave\joint')
    foreach ($candidate in $candidates) {
        $full = [IO.Path]::GetFullPath($candidate)
        if ($tried.Contains($full)) { continue }
        $tried.Add($full)
        if (Test-WenshuRepo $full) { return $full }
    }
    throw "找不到文枢仓库根目录。已尝试：$($tried -join '；')。请用 -WenshuRoot 指定包含 backend/mvnw.cmd 与 frontend/package.json 的目录。"
}

function Resolve-BindingsFile([string]$Path) {
    if ([string]::IsNullOrWhiteSpace($Path)) {
        throw '缺少 -BindingsFile。请指向已准备好的本地绑定 JSON 文件；脚本不会创建或修改该文件。'
    }
    $full = Resolve-FullPath $Path
    if (-not (Test-Path -LiteralPath $full -PathType Leaf)) {
        throw "绑定文件不存在：$full。请用 -BindingsFile 指向已准备好的本地绑定 JSON 文件（脚本不会创建或修改它）。"
    }
    try {
        $obj = Get-Content -LiteralPath $full -Raw -Encoding UTF8 | ConvertFrom-Json -ErrorAction Stop
    } catch {
        throw "绑定文件不是有效的 JSON：$full（$($_.Exception.Message)）"
    }
    if ($null -eq $obj) { throw "绑定文件内容为空或为 null：$full" }
    if ($obj -isnot [System.Management.Automation.PSCustomObject]) {
        throw "绑定文件顶层应为 JSON 对象：$full"
    }
    return $full
}

# ---------------------------------------------------------------- 状态与锁

function Resolve-StateDir([string]$Override) {
    if (-not [string]::IsNullOrWhiteSpace($Override)) { return (Resolve-FullPath $Override) }
    if (-not [string]::IsNullOrWhiteSpace($env:LOCALAPPDATA)) { return (Join-Path $env:LOCALAPPDATA 'SmartLessonJoint') }
    return (Join-Path ([IO.Path]::GetTempPath()) 'SmartLessonJoint')
}

function Get-StateFilePath([string]$StateDir) { return (Join-Path $StateDir 'joint-state.json') }
function Get-JointLogDir([string]$StateDir) { return (Join-Path $StateDir 'logs') }

function Read-JointState([string]$StateDir) {
    $path = Get-StateFilePath $StateDir
    if (-not (Test-Path -LiteralPath $path -PathType Leaf)) { return $null }
    try {
        $state = Get-Content -LiteralPath $path -Raw -Encoding UTF8 | ConvertFrom-Json -ErrorAction Stop
    } catch {
        throw "状态文件损坏：$path（$($_.Exception.Message)）。确认没有由本脚本启动的服务后，可手动删除该文件。"
    }
    if ($null -eq $state -or -not $state.PSObject.Properties['services']) {
        throw "状态文件格式无效：$path。确认没有由本脚本启动的服务后，可手动删除该文件。"
    }
    return $state
}

function Write-JointState([string]$StateDir, $State) {
    if (-not (Test-Path -LiteralPath $StateDir -PathType Container)) {
        New-Item -ItemType Directory -Path $StateDir -Force | Out-Null
    }
    $path = Get-StateFilePath $StateDir
    $tmp = Join-Path $StateDir ("joint-state.tmp-" + $PID + '-' + [guid]::NewGuid().ToString('N'))
    $json = $State | ConvertTo-Json -Depth 10
    Set-Content -LiteralPath $tmp -Value $json -Encoding UTF8
    [IO.File]::Move($tmp, $path, $true)
}

function Remove-JointState([string]$StateDir) {
    $path = Get-StateFilePath $StateDir
    if (Test-Path -LiteralPath $path -PathType Leaf) {
        Remove-Item -LiteralPath $path -Force
    }
}

function Enter-JointLock([string]$StateDir) {
    $hashBytes = [System.Security.Cryptography.SHA256]::HashData([Text.Encoding]::UTF8.GetBytes($StateDir.ToLowerInvariant()))
    $hash = [Convert]::ToHexString($hashBytes).Substring(0, 16)
    $mutex = [System.Threading.Mutex]::new($false, "Local\SmartLessonJoint_$hash")
    $acquired = $false
    try {
        $acquired = $mutex.WaitOne(0)
    } catch [System.Threading.AbandonedMutexException] {
        $acquired = $true
    }
    if (-not $acquired) {
        $mutex.Dispose()
        throw '另一个联合启动或停止脚本正在运行，请稍后重试。'
    }
    return $mutex
}

function Exit-JointLock($Mutex) {
    if ($null -ne $Mutex) {
        try { $Mutex.ReleaseMutex() } catch { }
        try { $Mutex.Dispose() } catch { }
    }
}

# ---------------------------------------------------------------- 环境变量契约

function Get-JointContractEnv([string]$BindingsFile) {
    $hostName = $script:JointHost
    return @{
        'camp-backend' = [ordered]@{
            COURSEWEAVE_ENABLED       = 'true'
            COURSEWEAVE_BASE_URL      = "http://${hostName}:$($script:JointPorts.WenshuBackend)"
            COURSEWEAVE_BINDINGS_FILE = $BindingsFile
            AGENTIC_MODE              = 'mock'
        }
        'camp-frontend' = [ordered]@{
            VUE_APP_COURSEWEAVE_URL = "http://${hostName}:$($script:JointPorts.WenshuFrontend)"
            STUDENT_API_TARGET      = "http://${hostName}:$($script:JointPorts.CampBackend)"
        }
        'wenshu-frontend' = [ordered]@{
            VITE_CAMP_URL   = "http://${hostName}:$($script:JointPorts.CampFrontend)"
            CAMP_API_TARGET = "http://${hostName}:$($script:JointPorts.CampBackend)"
            COURSE_PROXY    = "http://${hostName}:$($script:JointPorts.WenshuBackend)"
        }
    }
}

function Invoke-WithChildEnvironment {
    param(
        [string[]]$RemovePatterns = @(),
        [System.Collections.IDictionary]$EnvMap = @{},
        [scriptblock]$Action
    )
    $saved = [System.Collections.Hashtable]::new([System.StringComparer]::OrdinalIgnoreCase)
    $toRemove = [System.Collections.Generic.List[string]]::new()
    $allKeys = @([Environment]::GetEnvironmentVariables('Process').Keys)
    foreach ($key in $allKeys) {
        foreach ($pattern in $RemovePatterns) {
            if ([regex]::IsMatch([string]$key, $pattern, [System.Text.RegularExpressions.RegexOptions]::IgnoreCase)) {
                $toRemove.Add([string]$key)
                break
            }
        }
    }
    foreach ($key in $toRemove) {
        if (-not $saved.ContainsKey($key)) { $saved[$key] = [Environment]::GetEnvironmentVariable($key, 'Process') }
    }
    foreach ($key in @($EnvMap.Keys)) {
        if (-not $saved.ContainsKey([string]$key)) { $saved[[string]$key] = [Environment]::GetEnvironmentVariable([string]$key, 'Process') }
    }
    try {
        foreach ($key in $toRemove) { [Environment]::SetEnvironmentVariable($key, $null, 'Process') }
        foreach ($key in @($EnvMap.Keys)) { [Environment]::SetEnvironmentVariable([string]$key, [string]$EnvMap[$key], 'Process') }
        return & $Action
    } finally {
        foreach ($key in @($saved.Keys)) {
            try { [Environment]::SetEnvironmentVariable([string]$key, $saved[$key], 'Process') } catch { }
        }
    }
}

# ---------------------------------------------------------------- 外部命令与工具链

function Resolve-Executable([string]$Name) {
    try {
        $cmd = Get-Command $Name -CommandType Application -ErrorAction Stop | Select-Object -First 1
        if ($cmd) { return $cmd.Source }
    } catch { }
    return $null
}

function Invoke-ExternalVersion {
    param([string]$FilePath, [string]$Arguments = '', [int]$TimeoutSeconds = 25)
    $psi = [System.Diagnostics.ProcessStartInfo]::new()
    if ($FilePath -match '\.(cmd|bat)$') {
        $psi.FileName = if ($env:ComSpec) { $env:ComSpec } else { 'cmd.exe' }
        $psi.Arguments = '/d /s /c ""' + $FilePath + '" ' + $Arguments + '"'
    } else {
        $psi.FileName = $FilePath
        $psi.Arguments = $Arguments
    }
    $psi.UseShellExecute = $false
    $psi.CreateNoWindow = $true
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    try {
        $proc = [System.Diagnostics.Process]::Start($psi)
    } catch {
        return [pscustomobject]@{ ExitCode = -1; Output = ''; Error = $_.Exception.Message }
    }
    $outTask = $proc.StandardOutput.ReadToEndAsync()
    $errTask = $proc.StandardError.ReadToEndAsync()
    if (-not $proc.WaitForExit($TimeoutSeconds * 1000)) {
        try { $proc.Kill($true) } catch { }
        return [pscustomobject]@{ ExitCode = -1; Output = ''; Error = "执行超时（$TimeoutSeconds 秒）" }
    }
    try { $proc.WaitForExit() } catch { }
    return [pscustomobject]@{
        ExitCode = $proc.ExitCode
        Output   = $outTask.GetAwaiter().GetResult()
        Error    = $errTask.GetAwaiter().GetResult()
    }
}

function Get-JavaHomeHint([string]$JavaPath) {
    if ([string]::IsNullOrWhiteSpace($JavaPath)) { return $null }
    $m = [regex]::Match($JavaPath, '^(?<root>.+?)\\bin\\java(w)?\.exe$', [System.Text.RegularExpressions.RegexOptions]::IgnoreCase)
    if (-not $m.Success) { return $null }
    $root = $m.Groups['root'].Value
    if (Test-Path -LiteralPath (Join-Path $root 'bin\javac.exe') -PathType Leaf) { return $root }
    return $null
}

function Resolve-JavaRuntime([string]$Override) {
    $candidate = $null
    if (-not [string]::IsNullOrWhiteSpace($Override)) {
        $candidate = Resolve-FullPath $Override
        if (-not (Test-Path -LiteralPath $candidate -PathType Leaf)) { throw "找不到 -JavaCmd 指定的 java：$candidate" }
    } elseif (-not [string]::IsNullOrWhiteSpace($env:JAVA_HOME) -and (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin\java.exe') -PathType Leaf)) {
        $candidate = Join-Path $env:JAVA_HOME 'bin\java.exe'
    } else {
        $candidate = Resolve-Executable 'java.exe'
        if (-not $candidate) { $candidate = Resolve-Executable 'java' }
    }
    if (-not $candidate) {
        throw '找不到 java。请安装 JDK 21 并设置 JAVA_HOME 或把 java 加入 PATH（也可用 -JavaCmd 指定）。'
    }
    $res = Invoke-ExternalVersion -FilePath $candidate -Arguments '-version'
    $text = $res.Output + "`n" + $res.Error
    $m = [regex]::Match($text, 'version\s+"(?<v>[^"]+)"')
    if ($res.ExitCode -ne 0 -or -not $m.Success) { throw "无法读取 Java 版本（$candidate）。$($res.Error)" }
    $ver = $m.Groups['v'].Value
    $major = 0
    if ($ver -match '^1\.(\d+)') { $major = [int]$Matches[1] }
    elseif ($ver -match '^(\d+)') { $major = [int]$Matches[1] }
    if ($major -le 0) { throw "无法解析 Java 版本：$ver" }
    if ($major -lt 21) { throw "Java 版本过低：$ver（联合运行需要 JDK 21+；请设置 JAVA_HOME 或指定可用的 -JavaCmd）。" }
    return [pscustomobject]@{
        Path    = [IO.Path]::GetFullPath($candidate)
        Version = $ver
        Major   = $major
        Dir     = [IO.Path]::GetFullPath((Split-Path -Parent $candidate))
        Home    = (Get-JavaHomeHint $candidate)
    }
}

function Resolve-NodeToolchain {
    $node = Resolve-Executable 'node.exe'
    if (-not $node) { $node = Resolve-Executable 'node' }
    if (-not $node) { throw '找不到 node。请安装 Node.js 22.16+（Vite 8 建议版本）并加入 PATH。' }
    $npm = Resolve-Executable 'npm.cmd'
    if (-not $npm) { $npm = Resolve-Executable 'npm' }
    if (-not $npm) { throw '找不到 npm。请安装含 npm 的 Node.js 并加入 PATH。' }
    $nodeRes = Invoke-ExternalVersion -FilePath $node -Arguments '--version'
    $nodeVer = ($nodeRes.Output + ' ' + $nodeRes.Error).Trim()
    $m = [regex]::Match($nodeVer, '^v?(?<major>\d+)\.(?<minor>\d+)')
    if ($nodeRes.ExitCode -ne 0 -or -not $m.Success) { throw "无法读取 Node.js 版本（$node）。" }
    $major = [int]$m.Groups['major'].Value
    $minor = [int]$m.Groups['minor'].Value
    if ($major -lt 22 -or ($major -eq 22 -and $minor -lt 12)) {
        throw "Node.js 版本过低：$nodeVer（Vite 8 至少需要 22.12，建议 22.16+）。"
    }
    $npmRes = Invoke-ExternalVersion -FilePath $npm -Arguments '--version'
    $npmVer = ($npmRes.Output + ' ' + $npmRes.Error).Trim()
    if ($npmRes.ExitCode -ne 0) { throw "npm 无法运行（$npm）。" }
    return [pscustomobject]@{
        NodePath    = [IO.Path]::GetFullPath($node)
        NpmPath     = [IO.Path]::GetFullPath($npm)
        NodeVersion = $nodeVer
        NpmVersion  = $npmVer
        NodeMajor   = $major
        NodeMinor   = $minor
        NodeDir     = [IO.Path]::GetFullPath((Split-Path -Parent $node))
        NpmDir      = [IO.Path]::GetFullPath((Split-Path -Parent $npm))
    }
}

function Resolve-CampMaven([string]$Override, [string]$SmartLessonRoot) {
    $candidates = [System.Collections.Generic.List[string]]::new()
    if (-not [string]::IsNullOrWhiteSpace($Override)) {
        $candidates.Add((Resolve-FullPath $Override))
    } else {
        foreach ($name in @('mvn.cmd', 'mvn')) {
            $found = Resolve-Executable $name
            if ($found) { $candidates.Add($found) }
        }
        if (-not [string]::IsNullOrWhiteSpace($env:MAVEN_HOME)) {
            $candidates.Add((Join-Path $env:MAVEN_HOME 'bin\mvn.cmd'))
        }
        $candidates.Add('C:\Users\maoru\tools\apache-maven-3.9.10\bin\mvn.cmd')
        if ($SmartLessonRoot) {
            $candidates.Add((Join-Path $SmartLessonRoot 'backend\mvnw.cmd'))
        }
    }
    foreach ($candidate in $candidates) {
        if ($candidate -and (Test-Path -LiteralPath $candidate -PathType Leaf)) {
            $full = [IO.Path]::GetFullPath($candidate)
            return [pscustomobject]@{ Path = $full; Dir = [IO.Path]::GetFullPath((Split-Path -Parent $full)) }
        }
    }
    throw '找不到 Maven（mvn.cmd）。请把 Maven 加入 PATH、设置 MAVEN_HOME，或用 -MavenCmd 指定（例如 C:\Users\maoru\tools\apache-maven-3.9.10\bin\mvn.cmd）。'
}

function Get-WenshuBackendJarInfo([string]$WenshuRoot) {
    $backend = Join-Path $WenshuRoot 'backend'
    $target = Join-Path $backend 'target'
    $jar = $null
    if (Test-Path -LiteralPath $target -PathType Container) {
        $exact = Join-Path $target 'backend-0.0.1-SNAPSHOT.jar'
        if (Test-Path -LiteralPath $exact -PathType Leaf) {
            $jar = $exact
        } else {
            $found = @(Get-ChildItem -LiteralPath $target -Filter 'backend-*.jar' -File -ErrorAction SilentlyContinue |
                Where-Object { $_.Name -notmatch '(-sources|-javadoc|\.original)$' } |
                Sort-Object LastWriteTimeUtc -Descending)
            if ($found.Count -gt 0) { $jar = $found[0].FullName }
        }
    }
    $needsBuild = $false
    if (-not $jar) {
        $needsBuild = $true
    } else {
        $jarTime = (Get-Item -LiteralPath $jar).LastWriteTimeUtc
        $inputs = [System.Collections.Generic.List[object]]::new()
        $pom = Join-Path $backend 'pom.xml'
        if (Test-Path -LiteralPath $pom -PathType Leaf) { $inputs.Add((Get-Item -LiteralPath $pom)) }
        $src = Join-Path $backend 'src'
        if (Test-Path -LiteralPath $src -PathType Container) {
            foreach ($f in @(Get-ChildItem -LiteralPath $src -Recurse -File -ErrorAction SilentlyContinue)) { $inputs.Add($f) }
        }
        foreach ($f in $inputs) {
            if ($f.LastWriteTimeUtc -gt $jarTime) { $needsBuild = $true; break }
        }
    }
    return [pscustomobject]@{ JarPath = $jar; NeedsBuild = $needsBuild }
}

# ---------------------------------------------------------------- 端口、HTTP、进程

function Test-TcpReachable {
    param([string]$TargetHost = '127.0.0.1', [int]$Port, [int]$TimeoutMs = 500)
    $client = [System.Net.Sockets.TcpClient]::new()
    try {
        $task = $client.ConnectAsync($TargetHost, $Port)
        try {
            if ($task.Wait($TimeoutMs) -and $client.Connected) { return $true }
        } catch { return $false }
        return $false
    } catch {
        return $false
    } finally {
        try { $client.Dispose() } catch { }
    }
}

function Get-PortOwnerProcess([int]$Port) {
    try {
        $conn = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction Stop | Select-Object -First 1
        if ($conn) {
            $owningPid = [int]$conn.OwningProcess
            $name = '未知'
            try { $name = (Get-Process -Id $owningPid -ErrorAction Stop).ProcessName } catch { }
            return [pscustomobject]@{ ProcessId = $owningPid; Name = $name }
        }
    } catch { }
    return $null
}

function Invoke-JointHttpProbe {
    param([string]$Url, [int]$TimeoutSec = 2)
    try {
        $resp = Invoke-WebRequest -Uri $Url -Method Get -TimeoutSec $TimeoutSec -SkipHttpErrorCheck -NoProxy -ErrorAction Stop
        return [int]$resp.StatusCode
    } catch {
        return $null
    }
}

function Get-JdbcEndpoint([string]$Url) {
    if ([string]::IsNullOrWhiteSpace($Url)) { return $null }
    $m = [regex]::Match($Url, '^jdbc:[a-z0-9]+://(?<host>\[[^\]]+\]|[^/:?;]+)(?::(?<port>\d+))?/(?<db>[^?;]+)', [System.Text.RegularExpressions.RegexOptions]::IgnoreCase)
    if (-not $m.Success) { return $null }
    $db = [uri]::UnescapeDataString($m.Groups['db'].Value)
    $h = $m.Groups['host'].Value.Trim('[', ']')
    $port = $null
    if ($m.Groups['port'].Success) { $port = [int]$m.Groups['port'].Value }
    return [pscustomobject]@{ Host = $h; Port = $port; Database = $db }
}

function Get-SanitizedJdbcUrl([string]$Url) {
    if ([string]::IsNullOrWhiteSpace($Url)) { return '' }
    $clean = [regex]::Replace($Url, '(?i)(password|pwd)=([^&;]+)', '$1=***')
    $clean = [regex]::Replace($clean, '(?i)(//)([^/@:]+):([^/@]+)@', '$1$2:***@')
    return $clean
}

function Get-ProcessStartTicks([int]$ProcessId) {
    try {
        $p = Get-Process -Id $ProcessId -ErrorAction Stop
        return [long]$p.StartTime.ToUniversalTime().Ticks
    } catch {
        return $null
    }
}

function Get-CimProcess([int]$ProcessId) {
    try {
        return (Get-CimInstance Win32_Process -Filter "ProcessId = $ProcessId" -ErrorAction Stop)
    } catch {
        return $null
    }
}

function Get-CimProcessTicks($CimProcess) {
    if ($null -eq $CimProcess) { return $null }
    try { return [long]([datetime]$CimProcess.CreationDate).ToUniversalTime().Ticks } catch { return $null }
}

function Get-DescendantProcessList {
    param([int[]]$RootPids, [hashtable]$RootTicksByPid)
    $result = [System.Collections.Generic.List[object]]::new()
    $all = @(Get-CimInstance Win32_Process -ErrorAction Stop)
    $byParent = @{}
    foreach ($p in $all) {
        $parentId = [int]$p.ParentProcessId
        if (-not $byParent.ContainsKey($parentId)) { $byParent[$parentId] = [System.Collections.Generic.List[object]]::new() }
        $byParent[$parentId].Add($p)
    }
    $queue = [System.Collections.Generic.Queue[object]]::new()
    foreach ($rp in $RootPids) {
        $queue.Enqueue([pscustomobject]@{ Pid = [int]$rp; RootTicks = [long]$RootTicksByPid[[int]$rp] })
    }
    $seen = [System.Collections.Generic.HashSet[int]]::new()
    while ($queue.Count -gt 0) {
        $cur = $queue.Dequeue()
        if (-not $byParent.ContainsKey($cur.Pid)) { continue }
        foreach ($child in $byParent[$cur.Pid]) {
            $childId = [int]$child.ProcessId
            if ($seen.Contains($childId)) { continue }
            $childTicks = Get-CimProcessTicks $child
            if ($null -eq $childTicks) { continue }
            if ([long]$childTicks -lt ([long]$cur.RootTicks - $script:JointTicksTolerance)) { continue }
            $null = $seen.Add($childId)
            $result.Add([pscustomobject]@{
                    ProcessId       = $childId
                    Name            = [string]$child.Name
                    StartTicks      = [long]$childTicks
                    ParentProcessId = [int]$child.ParentProcessId
                })
            $queue.Enqueue([pscustomobject]@{ Pid = $childId; RootTicks = [long]$childTicks })
        }
    }
    return $result
}

function Get-JointProcessTree {
    param([int]$RootPid, [long]$RootStartTicks)
    $list = [System.Collections.Generic.List[object]]::new()
    $rootCim = Get-CimProcess $RootPid
    $rootName = if ($rootCim) { [string]$rootCim.Name } else { '' }
    $logicParent = if ($rootCim) { [int]$rootCim.ParentProcessId } else { 0 }
    $list.Add([pscustomobject]@{ ProcessId = $RootPid; Name = $rootName; StartTicks = $RootStartTicks; ParentProcessId = $logicParent; IsRoot = $true })
    $descendants = Get-DescendantProcessList -RootPids @($RootPid) -RootTicksByPid @{ $RootPid = $RootStartTicks }
    foreach ($d in $descendants) {
        $list.Add([pscustomobject]@{ ProcessId = [int]$d.ProcessId; Name = [string]$d.Name; StartTicks = [long]$d.StartTicks; ParentProcessId = [int]$d.ParentProcessId; IsRoot = $false })
    }
    return $list
}

function Test-OwnedProcess {
    param([int]$ProcessId, [long]$StartTicks)
    $actual = Get-ProcessStartTicks $ProcessId
    if ($null -eq $actual) { return [pscustomobject]@{ State = 'Exited'; ProcessId = $ProcessId; Reason = '进程已退出' } }
    if ([math]::Abs([long]$actual - [long]$StartTicks) -le $script:JointTicksTolerance) {
        return [pscustomobject]@{ State = 'Owned'; ProcessId = $ProcessId; Reason = '' }
    }
    return [pscustomobject]@{ State = 'Mismatch'; ProcessId = $ProcessId; Reason = '创建时间不一致，PID 可能已被其他进程复用' }
}

function Test-RootIdentity($Entry) {
    $rootPid = [int]$Entry.rootPid
    $rootTicks = [long]$Entry.rootStartTicks
    $check = Test-OwnedProcess -ProcessId $rootPid -StartTicks $rootTicks
    if ($check.State -ne 'Owned') { return $check }
    $marker = [string]$Entry.marker
    if (-not [string]::IsNullOrWhiteSpace($marker)) {
        $cim = Get-CimProcess $rootPid
        if ($null -ne $cim -and -not [string]::IsNullOrWhiteSpace([string]$cim.CommandLine) -and ([string]$cim.CommandLine) -notlike "*$marker*") {
            return [pscustomobject]@{ State = 'Mismatch'; ProcessId = $rootPid; Reason = "命令行不包含预期标记'$marker'" }
        }
    }
    return $check
}

function Get-JointStateLiveness($State) {
    $details = [System.Collections.Generic.List[string]]::new()
    if ($null -eq $State) { return [pscustomobject]@{ Running = $false; Details = $details } }
    foreach ($svc in @($State.services)) {
        $alive = $false
        if ($null -ne $svc -and $svc.PSObject.Properties['rootPid']) {
            if ((Test-RootIdentity $svc).State -eq 'Owned') { $alive = $true }
        }
        if (-not $alive -and $null -ne $svc -and $svc.PSObject.Properties['processes']) {
            foreach ($p in @($svc.processes)) {
                if ($null -eq $p) { continue }
                if ((Test-OwnedProcess -ProcessId ([int]$p.pid) -StartTicks ([long]$p.startTicks)).State -eq 'Owned') { $alive = $true; break }
            }
        }
        if ($alive) {
            $title = if ($svc.PSObject.Properties['title']) { [string]$svc.title } else { [string]$svc.id }
            $portText = if ($svc.PSObject.Properties['port']) { [string]$svc.port } else { '?' }
            $details.Add("$title（端口 $portText）")
        }
    }
    return [pscustomobject]@{ Running = ($details.Count -gt 0); Details = $details }
}

function Stop-JointServiceProcesses {
    param($Service, [switch]$DryRun)
    if ($Service -is [System.Collections.IDictionary]) {
        $Service = $Service | ConvertTo-Json -Depth 10 | ConvertFrom-Json
    }
    $result = [pscustomobject]@{
        Planned       = [System.Collections.Generic.List[object]]::new()
        Stopped       = [System.Collections.Generic.List[object]]::new()
        Skipped       = [System.Collections.Generic.List[object]]::new()
        Failed        = [System.Collections.Generic.List[object]]::new()
        AlreadyExited = 0
    }
    $candidates = [System.Collections.Generic.List[object]]::new()
    $seenPids = [System.Collections.Generic.HashSet[int]]::new()
    $rootPid = [int]$Service.rootPid
    $rootTicks = [long]$Service.rootStartTicks
    $rootTitle = if ($Service.PSObject.Properties['title']) { [string]$Service.title } else { [string]$Service.id }

    $rootOwned = $false
    $rootCheck = Test-RootIdentity $Service
    if ($rootCheck.State -eq 'Owned') {
        $rootOwned = $true
    } elseif ($rootCheck.State -eq 'Mismatch') {
        $result.Skipped.Add([pscustomobject]@{ ProcessId = $rootPid; Name = $rootTitle; Reason = $rootCheck.Reason })
    }

    $processEntries = @()
    if ($Service.PSObject.Properties['processes'] -and $null -ne $Service.processes) {
        $processEntries = @($Service.processes)
    }
    foreach ($p in $processEntries) {
        if ($null -eq $p) { continue }
        $pidValue = [int]$p.pid
        if (-not $seenPids.Add($pidValue)) { continue }
        $check = Test-OwnedProcess -ProcessId $pidValue -StartTicks ([long]$p.startTicks)
        if ($check.State -eq 'Exited') { $result.AlreadyExited++; continue }
        if ($check.State -eq 'Mismatch') {
            $result.Skipped.Add([pscustomobject]@{ ProcessId = $pidValue; Name = [string]$p.name; Reason = $check.Reason })
            continue
        }
        if ($pidValue -eq $rootPid -and -not $rootOwned) { continue }
        $candidates.Add([pscustomobject]@{
                ProcessId  = $pidValue
                Name       = if ($p.PSObject.Properties['name']) { [string]$p.name } else { '' }
                StartTicks = [long]$p.startTicks
                IsRoot     = ($pidValue -eq $rootPid)
            })
    }

    if ($rootOwned) {
        $descendants = Get-DescendantProcessList -RootPids @($rootPid) -RootTicksByPid @{ $rootPid = $rootTicks }
        foreach ($d in $descendants) {
            if ($seenPids.Add([int]$d.ProcessId)) {
                $candidates.Add([pscustomobject]@{
                        ProcessId  = [int]$d.ProcessId
                        Name       = [string]$d.Name
                        StartTicks = [long]$d.StartTicks
                        IsRoot     = $false
                    })
            }
        }
    }

    $ordered = @($candidates | Sort-Object -Property @{ Expression = { $_.StartTicks }; Descending = $true }, @{ Expression = { $_.IsRoot }; Descending = $false })
    foreach ($c in $ordered) {
        if ($DryRun) {
            $result.Planned.Add($c)
            continue
        }
        try {
            $null = Get-Process -Id $c.ProcessId -ErrorAction Stop
            Stop-Process -Id $c.ProcessId -Force -ErrorAction Stop
            $result.Stopped.Add($c)
        } catch {
            if ($null -eq (Get-ProcessStartTicks $c.ProcessId)) {
                $result.AlreadyExited++
            } else {
                $result.Failed.Add([pscustomobject]@{ ProcessId = $c.ProcessId; Name = $c.Name; Reason = $_.Exception.Message })
            }
        }
    }

    if (-not $DryRun -and $result.Stopped.Count -gt 0) {
        $deadline = [DateTime]::UtcNow.AddSeconds(5)
        do {
            $aliveStopped = @($result.Stopped | Where-Object { $null -ne (Get-ProcessStartTicks $_.ProcessId) })
            if ($aliveStopped.Count -eq 0) { break }
            Start-Sleep -Milliseconds 200
        } while ([DateTime]::UtcNow -lt $deadline)
        foreach ($s in @($result.Stopped)) {
            if ($null -ne (Get-ProcessStartTicks $s.ProcessId)) {
                $result.Failed.Add([pscustomobject]@{ ProcessId = $s.ProcessId; Name = $s.Name; Reason = '停止后进程仍存在' })
                [void]$result.Stopped.Remove($s)
            }
        }
    }
    return $result
}

function Get-LogTail {
    param([string]$Path, [int]$Lines = 15)
    if ([string]::IsNullOrWhiteSpace($Path) -or -not (Test-Path -LiteralPath $Path -PathType Leaf)) { return '' }
    try {
        $content = @(Get-Content -LiteralPath $Path -Tail $Lines -ErrorAction Stop)
        if ($content.Count -gt 0) { return ($content -join [Environment]::NewLine) }
    } catch { }
    return ''
}

function New-CmdWrappedLaunch {
    param([string]$ScriptPath, [string]$Arguments = '')
    $cmdExe = if ($env:ComSpec) { $env:ComSpec } else { 'cmd.exe' }
    $argLine = '/d /s /c ""' + $ScriptPath + '"'
    if (-not [string]::IsNullOrWhiteSpace($Arguments)) { $argLine += ' ' + $Arguments }
    $argLine += '"'
    return [pscustomobject]@{ FilePath = $cmdExe; ArgumentLine = $argLine }
}

# ---------------------------------------------------------------- 预检上下文

function Get-JointPreflightContext {
    param(
        [string]$SmartLessonRootOverride,
        [string]$WenshuRootOverride,
        [string]$BindingsFile,
        [ValidateSet('Demo', 'ConfiguredDb')][string]$CampBackendMode = 'Demo',
        [string]$MavenCmdOverride,
        [string]$JavaCmdOverride,
        [string]$StateDirOverride,
        [switch]$SkipDbCheck,
        [switch]$SkipPortChecks
    )
    $checks = [System.Collections.Generic.List[object]]::new()
    $ctx = [pscustomobject]@{
        SmartLessonRoot             = $null
        WenshuRoot                  = $null
        BindingsFile                = $null
        CampBackendMode             = $CampBackendMode
        StateDir                    = (Resolve-StateDir $StateDirOverride)
        JavaCmd                     = $null
        JavaDir                     = $null
        JavaHome                    = $null
        JavaVersion                 = $null
        MavenCmd                    = $null
        MavenDir                    = $null
        NodePath                    = $null
        NpmPath                     = $null
        NodeDir                     = $null
        NpmDir                      = $null
        NodeVersion                 = $null
        NpmVersion                  = $null
        PwshExe                     = (Join-Path $PSHOME 'pwsh.exe')
        CampDemoScript              = $null
        WenshuAppPropertiesPath     = $null
        WenshuAppPropertiesTemplate = $null
        WenshuJarPath               = $null
        WenshuJarNeedsBuild         = $true
        Checks                      = $checks
        Failures                    = [System.Collections.Generic.List[object]]::new()
    }

    try {
        $ctx.SmartLessonRoot = Resolve-SmartLessonRoot $SmartLessonRootOverride
        Add-JointCheck $checks 'smart-lesson 根目录' 'PASS' $ctx.SmartLessonRoot
    } catch {
        Add-JointCheck $checks 'smart-lesson 根目录' 'FAIL' $_.Exception.Message
    }

    try {
        $smartForResolve = if ($ctx.SmartLessonRoot) { $ctx.SmartLessonRoot } else { '' }
        $ctx.WenshuRoot = Resolve-WenshuRoot -Override $WenshuRootOverride -SmartLessonRoot $smartForResolve
        Add-JointCheck $checks '文枢根目录' 'PASS' "$($ctx.WenshuRoot)（默认优先使用仓库内 courseweave/joint）"
    } catch {
        Add-JointCheck $checks '文枢根目录' 'FAIL' $_.Exception.Message
    }

    if ([string]::IsNullOrWhiteSpace($BindingsFile)) {
        Add-JointCheck $checks '绑定文件' 'FAIL' '缺少 -BindingsFile（用户显式指定的本地绑定 JSON 文件；脚本不会创建或修改它）。'
    } else {
        try {
            $ctx.BindingsFile = Resolve-BindingsFile $BindingsFile
            Add-JointCheck $checks '绑定文件' 'PASS' "$($ctx.BindingsFile)（JSON 有效，脚本只读不写）"
        } catch {
            Add-JointCheck $checks '绑定文件' 'FAIL' $_.Exception.Message
        }
    }

    try {
        $java = Resolve-JavaRuntime $JavaCmdOverride
        $ctx.JavaCmd = $java.Path
        $ctx.JavaDir = $java.Dir
        $ctx.JavaHome = $java.Home
        $ctx.JavaVersion = $java.Version
        Add-JointCheck $checks 'Java' 'PASS' "$($java.Version)（$($java.Path)）"
    } catch {
        Add-JointCheck $checks 'Java' 'FAIL' $_.Exception.Message
    }

    try {
        $node = Resolve-NodeToolchain
        $ctx.NodePath = $node.NodePath
        $ctx.NpmPath = $node.NpmPath
        $ctx.NodeDir = $node.NodeDir
        $ctx.NpmDir = $node.NpmDir
        $ctx.NodeVersion = $node.NodeVersion
        $ctx.NpmVersion = $node.NpmVersion
        $nodeStatus = if ($node.NodeMajor -gt 22 -or ($node.NodeMajor -eq 22 -and $node.NodeMinor -ge 16)) { 'PASS' } else { 'WARN' }
        Add-JointCheck $checks 'Node.js / npm' $nodeStatus "Node $($node.NodeVersion)，npm $($node.NpmVersion)；文枢建议 Node 22.16+ / npm 11"
    } catch {
        Add-JointCheck $checks 'Node.js / npm' 'FAIL' $_.Exception.Message
    }

    if ($ctx.WenshuRoot) {
        $mvnw = Join-Path $ctx.WenshuRoot 'backend\mvnw.cmd'
        if (Test-Path -LiteralPath $mvnw -PathType Leaf) {
            Add-JointCheck $checks '文枢 Maven Wrapper' 'PASS' $mvnw
        } else {
            Add-JointCheck $checks '文枢 Maven Wrapper' 'FAIL' "缺少 $mvnw"
        }
    }

    try {
        $maven = Resolve-CampMaven -Override $MavenCmdOverride -SmartLessonRoot $ctx.SmartLessonRoot
        $ctx.MavenCmd = $maven.Path
        $ctx.MavenDir = $maven.Dir
        Add-JointCheck $checks '营地 Maven' 'PASS' $maven.Path
    } catch {
        Add-JointCheck $checks '营地 Maven' 'FAIL' $_.Exception.Message
    }

    if ($ctx.SmartLessonRoot) {
        $smart = $ctx.SmartLessonRoot
        $missing = [System.Collections.Generic.List[string]]::new()
        $required = @(
            'backend\pom.xml', 'frontend\package.json', 'frontend\package-lock.json', 'frontend\vue.config.js',
            'backend\src\main\resources\schema-kingbase.sql'
        )
        if ($CampBackendMode -eq 'Demo') {
            $required += @(
                'docs\03-产品方案\T62-B-演示\start-demo.ps1',
                'docs\03-产品方案\T62-B-演示\notes.txt',
                'docs\03-产品方案\T62-B-演示\slice.mp4',
                'backend\src\test\resources\study-demo.sql',
                'backend\src\test\resources\tower-demo.sql',
                'backend\src\test\resources\atlas-demo.sql',
                'backend\src\test\resources\second-course-demo.sql'
            )
        }
        foreach ($rel in $required) {
            if (-not (Test-Path -LiteralPath (Join-Path $smart $rel) -PathType Leaf)) { $missing.Add($rel) }
        }
        if ($missing.Count -gt 0) {
            Add-JointCheck $checks 'smart-lesson 仓库文件' 'FAIL' ("缺少：" + ($missing -join '、'))
        } else {
            Add-JointCheck $checks 'smart-lesson 仓库文件' 'PASS' '后端、前端与隔离演示所需文件齐全'
        }
        $ctx.CampDemoScript = Join-Path $smart 'docs\03-产品方案\T62-B-演示\start-demo.ps1'

        $campFrontend = Join-Path $smart 'frontend'
        $vueCli = Join-Path $campFrontend 'node_modules\.bin\vue-cli-service.cmd'
        if ((Test-Path -LiteralPath (Join-Path $campFrontend 'node_modules') -PathType Container) -and (Test-Path -LiteralPath $vueCli -PathType Leaf)) {
            Add-JointCheck $checks '营地前端依赖' 'PASS' "已存在 node_modules（$campFrontend）"
        } else {
            Add-JointCheck $checks '营地前端依赖' 'FAIL' "缺少 node_modules 或 vue-cli-service。请先在 $campFrontend 执行：npm.cmd ci --no-audit --no-fund"
        }

        if ($CampBackendMode -eq 'ConfiguredDb') {
            $envFile = Join-Path $smart 'backend\.env'
            $hasEnvFile = Test-Path -LiteralPath $envFile -PathType Leaf
            $dbUrl = [Environment]::GetEnvironmentVariable('DB_URL')
            if ([string]::IsNullOrWhiteSpace($dbUrl) -and $hasEnvFile) {
                try {
                    foreach ($line in @(Get-Content -LiteralPath $envFile -ErrorAction Stop)) {
                        if ($line -match '^\s*DB_URL\s*=\s*(.+?)\s*$') { $dbUrl = $Matches[1].Trim().Trim('"').Trim("'"); break }
                    }
                } catch { }
            }
            if ([string]::IsNullOrWhiteSpace($dbUrl)) {
                Add-JointCheck $checks '营地已准备数据库配置' 'FAIL' "ConfiguredDb 模式需要 $envFile 中的 DB_URL 或环境变量 DB_URL；脚本不会初始化数据库。若不使用外部库，请改用默认的 -CampBackendMode Demo（仓库自带 H2 内存隔离演示）。"
            } elseif ($dbUrl -match '(?i)^jdbc:h2:') {
                Add-JointCheck $checks '营地已准备数据库配置' 'PASS' "使用 H2 配置（$((Get-SanitizedJdbcUrl $dbUrl))），脚本不执行初始化或覆盖。"
            } else {
                $ep = Get-JdbcEndpoint $dbUrl
                if (-not $ep) {
                    Add-JointCheck $checks '营地已准备数据库配置' 'FAIL' "无法解析 DB_URL（$((Get-SanitizedJdbcUrl $dbUrl))）。"
                } else {
                    $port = if ($ep.Port) { $ep.Port } else { 5432 }
                    if ($SkipDbCheck) {
                        Add-JointCheck $checks '营地已准备数据库配置' 'SKIP' "已跳过连通检查（$($ep.Host):$port/$($ep.Database)）"
                    } elseif (Test-TcpReachable -TargetHost $ep.Host -Port $port -TimeoutMs 2500) {
                        Add-JointCheck $checks '营地已准备数据库配置' 'PASS' "$($ep.Host):$port/$($ep.Database) 可连接（只读探测，不执行 SQL）"
                    } else {
                        Add-JointCheck $checks '营地已准备数据库配置' 'FAIL' "无法连接 $($ep.Host):$port/$($ep.Database)。请确认已准备的隔离演示库或隧道可用；脚本不会启动数据库。"
                    }
                }
            }
        }
    }

    if ($ctx.WenshuRoot) {
        $wenshu = $ctx.WenshuRoot
        $missing = [System.Collections.Generic.List[string]]::new()
        $required = @(
            'backend\pom.xml', 'backend\mvnw.cmd', 'frontend\package.json', 'frontend\package-lock.json',
            'backend\config\application-defaults.properties.example'
        )
        foreach ($rel in $required) {
            if (-not (Test-Path -LiteralPath (Join-Path $wenshu $rel) -PathType Leaf)) { $missing.Add($rel) }
        }
        if ($missing.Count -gt 0) {
            Add-JointCheck $checks '文枢仓库文件' 'FAIL' ("缺少：" + ($missing -join '、'))
        } else {
            Add-JointCheck $checks '文枢仓库文件' 'PASS' '后端、前端与默认配置模板齐全'
        }

        $ctx.WenshuAppPropertiesPath = Join-Path $wenshu 'backend\src\main\resources\application.properties'
        $ctx.WenshuAppPropertiesTemplate = Join-Path $wenshu 'backend\config\application-defaults.properties.example'
        if (Test-Path -LiteralPath $ctx.WenshuAppPropertiesPath -PathType Leaf) {
            Add-JointCheck $checks '文枢后端配置' 'PASS' "已存在 $($ctx.WenshuAppPropertiesPath)（不会覆盖）"
        } elseif (Test-Path -LiteralPath $ctx.WenshuAppPropertiesTemplate -PathType Leaf) {
            Add-JointCheck $checks '文枢后端配置' 'WARN' '缺少 application.properties；启动时将按仓库说明从未含密钥的示例复制（不覆盖已有文件）'
        } else {
            Add-JointCheck $checks '文枢后端配置' 'FAIL' "缺少配置模板 $($ctx.WenshuAppPropertiesTemplate)"
        }

        $wenshuFrontend = Join-Path $wenshu 'frontend'
        $viteBin = Join-Path $wenshuFrontend 'node_modules\.bin\vite.cmd'
        if ((Test-Path -LiteralPath (Join-Path $wenshuFrontend 'node_modules') -PathType Container) -and (Test-Path -LiteralPath $viteBin -PathType Leaf)) {
            Add-JointCheck $checks '文枢前端依赖' 'PASS' "已存在 node_modules（$wenshuFrontend）"
        } else {
            Add-JointCheck $checks '文枢前端依赖' 'FAIL' "缺少 node_modules 或 vite。请先在 $wenshuFrontend 执行：npm.cmd ci --no-audit --no-fund"
        }

        $jarInfo = Get-WenshuBackendJarInfo -WenshuRoot $wenshu
        $ctx.WenshuJarPath = $jarInfo.JarPath
        $ctx.WenshuJarNeedsBuild = $jarInfo.NeedsBuild
        if (-not $jarInfo.JarPath) {
            Add-JointCheck $checks '文枢后端构建产物' 'WARN' '未找到 backend/target/backend-*.jar；启动前会运行 mvnw.cmd -B -ntp -DskipTests package'
        } elseif ($jarInfo.NeedsBuild) {
            Add-JointCheck $checks '文枢后端构建产物' 'WARN' 'jar 早于源码或配置；启动前会重新运行 mvnw.cmd package'
        } else {
            Add-JointCheck $checks '文枢后端构建产物' 'PASS' $jarInfo.JarPath
        }

        $dbUrl = [Environment]::GetEnvironmentVariable('SMART_COURSE_DB_URL')
        $dbUser = [Environment]::GetEnvironmentVariable('SMART_COURSE_DB_USERNAME')
        $dbPass = [Environment]::GetEnvironmentVariable('SMART_COURSE_DB_PASSWORD')
        $missingDb = [System.Collections.Generic.List[string]]::new()
        if ([string]::IsNullOrWhiteSpace($dbUrl)) { $missingDb.Add('SMART_COURSE_DB_URL') }
        if ([string]::IsNullOrWhiteSpace($dbUser)) { $missingDb.Add('SMART_COURSE_DB_USERNAME') }
        if ($missingDb.Count -gt 0) {
            Add-JointCheck $checks '文枢演示库' 'FAIL' ("未设置 " + ($missingDb -join '、') + "。请先在当前终端把 SMART_COURSE_DB_URL、SMART_COURSE_DB_USERNAME、SMART_COURSE_DB_PASSWORD 指向已准备的隔离演示库；脚本不会初始化或覆盖数据库。")
        } else {
            $ep = Get-JdbcEndpoint $dbUrl
            if (-not $ep) {
                Add-JointCheck $checks '文枢演示库' 'FAIL' "无法解析 SMART_COURSE_DB_URL（$((Get-SanitizedJdbcUrl $dbUrl))），应为 jdbc:mysql://主机:端口/库名?... 形式。"
            } else {
                $dbPort = if ($ep.Port) { $ep.Port } else { 3306 }
                $passwordState = if ([string]::IsNullOrEmpty($dbPass)) { '空' } else { '已设置（不显示）' }
                $desc = "$($ep.Host):$dbPort/$($ep.Database)（用户已设置，密码$passwordState）"
                if ($SkipDbCheck) {
                    Add-JointCheck $checks '文枢演示库' 'SKIP' "已跳过连通检查：$desc"
                } elseif (Test-TcpReachable -TargetHost $ep.Host -Port $dbPort -TimeoutMs 2500) {
                    Add-JointCheck $checks '文枢演示库' 'PASS' "$desc 可连接；脚本只做只读连通检查，不执行任何 SQL 或 init.py。"
                } else {
                    Add-JointCheck $checks '文枢演示库' 'FAIL' "无法连接 $desc。请确认已准备的隔离 MySQL 演示库正在运行并已授权；脚本不会启动数据库，也不会执行 init.py。"
                }
            }
        }
    }

    if (-not $SkipPortChecks) {
        foreach ($entry in $script:JointPorts.GetEnumerator()) {
            $port = [int]$entry.Value
            if (Test-TcpReachable -TargetHost $script:JointHost -Port $port -TimeoutMs 400) {
                $owner = Get-PortOwnerProcess $port
                $ownerText = if ($owner) { "（PID $($owner.ProcessId) $($owner.Name)）" } else { '' }
                Add-JointCheck $checks "端口 $port" 'FAIL' "已被占用$ownerText。请先停止占用进程；脚本不会结束非本次启动的进程。"
            } else {
                Add-JointCheck $checks "端口 $port" 'PASS' "空闲（$($entry.Key)）"
            }
        }
    }

    foreach ($c in $checks) {
        if ($c.Status -eq 'FAIL') { $ctx.Failures.Add($c) }
    }
    return $ctx
}

function Build-JointRunPlans {
    param($Context)
    $contract = Get-JointContractEnv -BindingsFile $Context.BindingsFile
    $currentPath = [Environment]::GetEnvironmentVariable('PATH')
    if ($null -eq $currentPath) { $currentPath = '' }
    $pathPrefixes = [System.Collections.Generic.List[string]]::new()
    foreach ($dir in @($Context.JavaDir, $Context.MavenDir, $Context.NodeDir, $Context.NpmDir)) {
        if ([string]::IsNullOrWhiteSpace($dir)) { continue }
        if ($dir -match '^[A-Za-z]:\\?$') { continue }
        if (-not ($pathPrefixes | Where-Object { $_ -ieq $dir })) { $pathPrefixes.Add($dir) }
    }
    $childPath = if ($pathPrefixes.Count -gt 0) { ($pathPrefixes -join ';') + ';' + $currentPath } else { $currentPath }
    $hostName = $script:JointHost
    $plans = [System.Collections.Generic.List[object]]::new()

    $commonAiRemove = @(
        '^(ANTHROPIC_|OPENAI_|DEEPSEEK_|SILICONFLOW_|GEMINI_|DIFY_|TEACHING_|LESSON_LOCAL_MODEL_KEY|AI_API_KEY$|AI_API_BASE_URL$|AI_MODEL$|AI_PROVIDER$|WENSHU_DEEPSEEK|WENSHU_SCHOOL_DIFY|WENSHU_DIFY_URL|WENSHU_ENTRY$)',
        '^(JAVA_TOOL_OPTIONS|_JAVA_OPTIONS|JDK_JAVA_OPTIONS)$',
        '^COURSEWEAVE_'
    )

    if ($Context.WenshuRoot -and $Context.WenshuJarPath) {
        $backendDir = Join-Path $Context.WenshuRoot 'backend'
        $jarRelative = 'target\' + (Split-Path $Context.WenshuJarPath -Leaf)
        $javaArgs = '-Duser.timezone=Asia/Shanghai -Dfile.encoding=UTF-8 -jar "' + $jarRelative + '"'
        $launch = if ($Context.JavaCmd -match '\.(cmd|bat)$') {
            New-CmdWrappedLaunch -ScriptPath $Context.JavaCmd -Arguments $javaArgs
        } else {
            [pscustomobject]@{ FilePath = $Context.JavaCmd; ArgumentLine = $javaArgs }
        }
        $envMap = [ordered]@{
            SERVER_ADDRESS            = $hostName
            SERVER_PORT               = [string]$script:JointPorts.WenshuBackend
            WENSHU_AI_PROVIDER        = 'off'
            SMART_COURSE_MAIL_ENABLED = 'false'
            SMART_COURSE_DDL          = 'validate'
            FILE_UPLOAD_DIR           = if ([string]::IsNullOrWhiteSpace($env:FILE_UPLOAD_DIR)) { 'uploads' } else { [string]$env:FILE_UPLOAD_DIR }
            PATH                      = $childPath
        }
        if ($Context.JavaHome) { $envMap['JAVA_HOME'] = $Context.JavaHome }
        $remove = @($commonAiRemove) + @(
            '^SPRING_', '^SERVER_', '^AGENTIC_', '^WENSHU_', '^DB_(DRIVER|URL|USERNAME|PASSWORD)$',
            '^SMART_COURSE_DDL$', '^SMART_COURSE_SEED_', '^SMART_COURSE_KINGBASE_', '^SMART_COURSE_MAIL_'
        )
        $plans.Add([pscustomobject]@{
                Id             = 'wenshu-backend'
                Title          = $script:JointServiceTitles['wenshu-backend']
                Port           = $script:JointPorts.WenshuBackend
                ReadyUrl       = $script:JointReadyUrls['wenshu-backend']
                WorkDir        = $backendDir
                FilePath       = $launch.FilePath
                ArgumentLine   = $launch.ArgumentLine
                Env            = $envMap
                RemovePatterns = $remove
                RootMarker     = Split-Path $Context.WenshuJarPath -Leaf
                Description    = 'java -jar target\backend-*.jar（按文枢 README，监听 127.0.0.1:8080，WENSHU_AI_PROVIDER=off）'
            })
    }

    if ($Context.SmartLessonRoot) {
        $campEnv = [ordered]@{}
        foreach ($k in $contract['camp-backend'].Keys) { $campEnv[$k] = $contract['camp-backend'][$k] }
        $campRemove = @($commonAiRemove) + @('^SPRING_', '^SERVER_', '^AGENTIC_', '^SMART_COURSE_')
        if ($Context.CampBackendMode -eq 'Demo') {
            $argLine = '-NoProfile -ExecutionPolicy Bypass -File "' + $Context.CampDemoScript + '" -Port ' + $script:JointPorts.CampBackend + ' -MultiCourse'
            $campRemove += @('^DB_(DRIVER|URL|USERNAME|PASSWORD)$')
            $campEnv['PATH'] = $childPath
            $plans.Add([pscustomobject]@{
                    Id             = 'camp-backend'
                    Title          = $script:JointServiceTitles['camp-backend']
                    Port           = $script:JointPorts.CampBackend
                    ReadyUrl       = $script:JointReadyUrls['camp-backend']
                    WorkDir        = $Context.SmartLessonRoot
                    FilePath       = $Context.PwshExe
                    ArgumentLine   = $argLine
                    Env            = $campEnv
                    RemovePatterns = $campRemove
                    RootMarker     = 'start-demo.ps1'
                    Description    = '按仓库演示脚本 start-demo.ps1 -Port 8081 -MultiCourse（H2 内存隔离演示，不连接/初始化外部库）'
                })
        } else {
            $backendDir = Join-Path $Context.SmartLessonRoot 'backend'
            $launch = New-CmdWrappedLaunch -ScriptPath $Context.MavenCmd -Arguments '-B -ntp spring-boot:run'
            $campEnv['SERVER_ADDRESS'] = $hostName
            $campEnv['SERVER_PORT'] = [string]$script:JointPorts.CampBackend
            $campEnv['PATH'] = $childPath
            $plans.Add([pscustomobject]@{
                    Id             = 'camp-backend'
                    Title          = $script:JointServiceTitles['camp-backend']
                    Port           = $script:JointPorts.CampBackend
                    ReadyUrl       = $script:JointReadyUrls['camp-backend']
                    WorkDir        = $backendDir
                    FilePath       = $launch.FilePath
                    ArgumentLine   = $launch.ArgumentLine
                    Env            = $campEnv
                    RemovePatterns = $campRemove
                    RootMarker     = 'spring-boot:run'
                    Description    = 'mvn.cmd -B -ntp spring-boot:run（使用已准备的隔离演示库配置 DB_URL 或 backend/.env，不执行初始化）'
                })
        }
    }

    if ($Context.WenshuRoot -and $Context.NpmPath) {
        $frontendDir = Join-Path $Context.WenshuRoot 'frontend'
        $launch = New-CmdWrappedLaunch -ScriptPath $Context.NpmPath -Arguments ('run dev -- --host ' + $hostName + ' --port ' + $script:JointPorts.WenshuFrontend + ' --strictPort')
        $envMap = [ordered]@{}
        foreach ($k in $contract['wenshu-frontend'].Keys) { $envMap[$k] = $contract['wenshu-frontend'][$k] }
        $envMap['PATH'] = $childPath
        $remove = @($commonAiRemove) + @('^SMART_COURSE_', '^DB_(DRIVER|URL|USERNAME|PASSWORD)$', '^VITE_', '^VUE_APP_', '^CAMP_API_TARGET$', '^COURSE_PROXY$', '^STUDENT_API_TARGET$', '^NODE_ENV$')
        $plans.Add([pscustomobject]@{
                Id             = 'wenshu-frontend'
                Title          = $script:JointServiceTitles['wenshu-frontend']
                Port           = $script:JointPorts.WenshuFrontend
                ReadyUrl       = $script:JointReadyUrls['wenshu-frontend']
                WorkDir        = $frontendDir
                FilePath       = $launch.FilePath
                ArgumentLine   = $launch.ArgumentLine
                Env            = $envMap
                RemovePatterns = $remove
                RootMarker     = '--port ' + $script:JointPorts.WenshuFrontend
                Description    = 'npm.cmd run dev -- --host 127.0.0.1 --port 5173 --strictPort（Vite 开发服务器）'
            })
    }

    if ($Context.SmartLessonRoot -and $Context.NpmPath) {
        $frontendDir = Join-Path $Context.SmartLessonRoot 'frontend'
        $launch = New-CmdWrappedLaunch -ScriptPath $Context.NpmPath -Arguments ('run serve -- --host ' + $hostName + ' --port ' + $script:JointPorts.CampFrontend)
        $envMap = [ordered]@{}
        foreach ($k in $contract['camp-frontend'].Keys) { $envMap[$k] = $contract['camp-frontend'][$k] }
        $envMap['PATH'] = $childPath
        $remove = @($commonAiRemove) + @('^SMART_COURSE_', '^DB_(DRIVER|URL|USERNAME|PASSWORD)$', '^VITE_', '^VUE_APP_', '^CAMP_API_TARGET$', '^COURSE_PROXY$', '^STUDENT_API_TARGET$', '^NODE_ENV$')
        $plans.Add([pscustomobject]@{
                Id             = 'camp-frontend'
                Title          = $script:JointServiceTitles['camp-frontend']
                Port           = $script:JointPorts.CampFrontend
                ReadyUrl       = $script:JointReadyUrls['camp-frontend']
                WorkDir        = $frontendDir
                FilePath       = $launch.FilePath
                ArgumentLine   = $launch.ArgumentLine
                Env            = $envMap
                RemovePatterns = $remove
                RootMarker     = '--port ' + $script:JointPorts.CampFrontend
                Description    = 'npm.cmd run serve -- --host 127.0.0.1 --port 3000（Vue CLI 开发服务器）'
            })
    }

    return $plans
}

# ---------------------------------------------------------------- 启动入口与自检入口

function Get-ProcessStartTicksSafe([System.Diagnostics.Process]$Process) {
    try { return [long]$Process.StartTime.ToUniversalTime().Ticks } catch { }
    $cim = Get-CimProcess $Process.Id
    $ticks = Get-CimProcessTicks $cim
    if ($null -ne $ticks) { return [long]$ticks }
    return [long][DateTime]::UtcNow.Ticks
}

function Start-JointPlanProcess($Plan, [string]$LogDirectory) {
    $outLog = Join-Path $LogDirectory ($Plan.Id + '.out.log')
    $errLog = Join-Path $LogDirectory ($Plan.Id + '.err.log')
    foreach ($f in @($outLog, $errLog)) {
        if (Test-Path -LiteralPath $f -PathType Leaf) { Remove-Item -LiteralPath $f -Force -ErrorAction SilentlyContinue }
    }
    $proc = Invoke-WithChildEnvironment -RemovePatterns $Plan.RemovePatterns -EnvMap $Plan.Env -Action {
        Start-Process -FilePath $Plan.FilePath -ArgumentList $Plan.ArgumentLine -WorkingDirectory $Plan.WorkDir -WindowStyle Hidden -RedirectStandardOutput $outLog -RedirectStandardError $errLog -PassThru
    }
    if ($null -eq $proc) { throw "无法启动 $($Plan.Title)。" }
    return [pscustomobject]@{ Process = $proc; OutLog = $outLog; ErrLog = $errLog }
}

function Wait-JointServiceReady {
    param($Plan, [System.Diagnostics.Process]$Process, [string]$OutLog, [string]$ErrLog, [int]$Timeout)
    $deadline = [DateTime]::UtcNow.AddSeconds($Timeout)
    while ([DateTime]::UtcNow -lt $deadline) {
        try { $Process.Refresh() } catch { }
        if ($Process.HasExited) {
            $tail = (Get-LogTail -Path $ErrLog -Lines 12) + [Environment]::NewLine + (Get-LogTail -Path $OutLog -Lines 12)
            throw "$($Plan.Title) 进程在就绪前退出（退出码 $($Process.ExitCode)）。日志：$ErrLog；$OutLog`n$tail"
        }
        $code = Invoke-JointHttpProbe -Url $Plan.ReadyUrl -TimeoutSec 2
        if ($null -ne $code -and $code -ge 100) { return [int]$code }
        Start-Sleep -Milliseconds 700
    }
    $tail = (Get-LogTail -Path $ErrLog -Lines 12) + [Environment]::NewLine + (Get-LogTail -Path $OutLog -Lines 12)
    throw "等待 $($Plan.Title) 就绪超时（$Timeout 秒，探测 $($Plan.ReadyUrl)）。日志：$ErrLog；$OutLog`n$tail"
}

function New-ServiceRecord($Plan, $StartedInfo, [long]$RootTicks) {
    $rootName = ''
    try { $rootName = $StartedInfo.Process.ProcessName } catch { }
    return [ordered]@{
        id             = $Plan.Id
        title          = $Plan.Title
        port           = [int]$Plan.Port
        readyUrl       = $Plan.ReadyUrl
        marker         = $Plan.RootMarker
        description    = $Plan.Description
        rootPid        = [int]$StartedInfo.Process.Id
        rootStartTicks = [long]$RootTicks
        outLog         = $StartedInfo.OutLog
        errLog         = $StartedInfo.ErrLog
        readyAt        = $null
        processes      = @([ordered]@{ pid = [int]$StartedInfo.Process.Id; name = $rootName; startTicks = [long]$RootTicks; parentPid = 0; isRoot = $true })
    }
}

function Invoke-JointStart {
    [CmdletBinding()]
    param(
        [string]$SmartLessonRoot,
        [string]$WenshuRoot,
        [Parameter(Mandatory = $true)][string]$BindingsFile,
        [ValidateSet('Demo', 'ConfiguredDb')][string]$CampBackendMode = 'Demo',
        [string]$StateDir,
        [string]$MavenCmd,
        [string]$JavaCmd,
        [int]$TimeoutSeconds = 600,
        [switch]$NoBrowser,
        [switch]$DemoEntry,
        [switch]$DryRun
    )
    $ErrorActionPreference = 'Stop'
    $mutex = $null
    $exitCode = 0
    $logDir = $null
    $stateDirResolved = $null
    $state = $null
    $startedServices = [System.Collections.Generic.List[object]]::new()

    try {
        $smartRoot = Resolve-SmartLessonRoot $SmartLessonRoot
        $resolvedWenshu = Resolve-WenshuRoot -Override $WenshuRoot -SmartLessonRoot $smartRoot
        $resolvedBindings = Resolve-BindingsFile $BindingsFile
        $stateDirResolved = Resolve-StateDir $StateDir
        if (-not (Test-Path -LiteralPath $stateDirResolved -PathType Container)) { New-Item -ItemType Directory -Path $stateDirResolved -Force | Out-Null }
        $mutex = Enter-JointLock $stateDirResolved

        $existing = Read-JointState $stateDirResolved
        if ($null -ne $existing) {
            $liveness = Get-JointStateLiveness $existing
            if ($liveness.Running) {
                throw ("联合服务已在运行（" + ($liveness.Details -join '、') + "）。请先运行 Stop-Joint.ps1 停止后再启动；本脚本不会结束非本次启动的进程。")
            }
            if (-not $DryRun) {
                Remove-JointState $stateDirResolved
                Write-JointWarn '发现上次启动遗留的状态文件，但记录的服务均已退出，已安全清理后继续。'
            }
        }

        $ctx = Get-JointPreflightContext -SmartLessonRootOverride $smartRoot -WenshuRootOverride $resolvedWenshu -BindingsFile $resolvedBindings -CampBackendMode $CampBackendMode -MavenCmdOverride $MavenCmd -JavaCmdOverride $JavaCmd -StateDirOverride $stateDirResolved
        if ($ctx.Failures.Count -gt 0) {
            Write-JointCheckReport -Checks $ctx.Checks -OnlyProblems
            throw ("前置检查未通过（" + $ctx.Failures.Count + " 项）：" + [Environment]::NewLine + (($ctx.Failures | ForEach-Object { ' - ' + $_.Name + '：' + $_.Message }) -join [Environment]::NewLine))
        }
        Write-JointOk ("前置检查通过（" + $ctx.Checks.Count + " 项）。")

        if ($DryRun) {
            Write-JointCheckReport -Checks $ctx.Checks
            Write-JointStep 'DryRun 计划启动以下服务（不会创建进程、状态文件或修改任何文件）：'
            if (Test-Path -LiteralPath $ctx.WenshuAppPropertiesPath -PathType Leaf) {
                Write-JointStep "文枢后端配置：已存在 $($ctx.WenshuAppPropertiesPath)（不会覆盖）"
            } else {
                Write-JointStep "文枢后端配置：启动时将从 $($ctx.WenshuAppPropertiesTemplate) 复制到 $($ctx.WenshuAppPropertiesPath)（不覆盖已有文件）"
            }
            if ($ctx.WenshuJarNeedsBuild) {
                Write-JointStep '文枢后端构建产物：启动前将运行 backend\mvnw.cmd -B -ntp -DskipTests package'
            }
            $dryRunInfo = [pscustomobject]@{
                WenshuRoot = $resolvedWenshu; SmartLessonRoot = $smartRoot; BindingsFile = $resolvedBindings
                CampBackendMode = $CampBackendMode; StateDir = $stateDirResolved
                JavaCmd = $ctx.JavaCmd; JavaDir = $ctx.JavaDir; JavaHome = $ctx.JavaHome; MavenCmd = $ctx.MavenCmd; MavenDir = $ctx.MavenDir
                NodeDir = $ctx.NodeDir; NpmDir = $ctx.NpmDir; NpmPath = $ctx.NpmPath; PwshExe = $ctx.PwshExe
                CampDemoScript = $ctx.CampDemoScript; WenshuJarPath = if ($ctx.WenshuJarPath) { $ctx.WenshuJarPath } else { Join-Path $resolvedWenshu 'backend\target\backend-0.0.1-SNAPSHOT.jar' }
            }
            foreach ($plan in (Build-JointRunPlans -Context $dryRunInfo)) {
                Write-Host ("  [{0}] 端口 {1}  工作目录：{2}" -f $plan.Title, $plan.Port, $plan.WorkDir)
                Write-Host ("    命令：{0} {1}" -f $plan.FilePath, $plan.ArgumentLine)
                Write-Host ("    说明：{0}" -f $plan.Description)
                foreach ($key in $plan.Env.Keys) {
                    if ($key -eq 'PATH') { continue }
                    Write-Host ("    环境：{0}={1}" -f $key, $plan.Env[$key])
                }
            }
            Write-JointStep 'DryRun 完成：未启动任何服务，未创建状态文件，未打开浏览器。'
            return 0
        }

        $logDir = Get-JointLogDir $stateDirResolved
        if (-not (Test-Path -LiteralPath $logDir -PathType Container)) { New-Item -ItemType Directory -Path $logDir -Force | Out-Null }

        if (-not (Test-Path -LiteralPath $ctx.WenshuAppPropertiesPath -PathType Leaf)) {
            Copy-Item -LiteralPath $ctx.WenshuAppPropertiesTemplate -Destination $ctx.WenshuAppPropertiesPath
            Write-JointStep "已按仓库说明复制文枢后端默认配置（不含密钥）：$($ctx.WenshuAppPropertiesPath)"
        }
        $jarInfo = Get-WenshuBackendJarInfo -WenshuRoot $resolvedWenshu
        if ($jarInfo.NeedsBuild -or -not $jarInfo.JarPath) {
            $mvnw = if ($MavenCmd) { $ctx.MavenCmd } else { Join-Path $resolvedWenshu 'backend\mvnw.cmd' }
            $buildOut = Join-Path $logDir 'wenshu-backend-build.out.log'
            $buildErr = Join-Path $logDir 'wenshu-backend-build.err.log'
            Write-JointStep "正在构建文枢后端（$mvnw -B -ntp -DskipTests package，日志：$buildOut）..."
            $buildPath = if ($ctx.JavaDir) { $ctx.JavaDir + ';' + [Environment]::GetEnvironmentVariable('PATH') } else { [Environment]::GetEnvironmentVariable('PATH') }
            $buildEnv = @{ PATH = $buildPath }
            if ($ctx.JavaHome) { $buildEnv['JAVA_HOME'] = $ctx.JavaHome }
            $buildLaunch = New-CmdWrappedLaunch -ScriptPath $mvnw -Arguments '-B -ntp -DskipTests package'
            $buildProc = Invoke-WithChildEnvironment -RemovePatterns @('^(JAVA_TOOL_OPTIONS|_JAVA_OPTIONS|JDK_JAVA_OPTIONS)$', '^MAVEN_OPTS$') -EnvMap $buildEnv -Action {
                Start-Process -FilePath $buildLaunch.FilePath -ArgumentList $buildLaunch.ArgumentLine -WorkingDirectory (Join-Path $resolvedWenshu 'backend') -WindowStyle Hidden -RedirectStandardOutput $buildOut -RedirectStandardError $buildErr -PassThru
            }
            $finished = $buildProc.WaitForExit(900000)
            if (-not $finished) {
                try { Stop-Process -Id $buildProc.Id -Force -ErrorAction SilentlyContinue } catch { }
                throw "文枢后端构建超时（900 秒）。日志：$buildOut；$buildErr"
            }
            if ($buildProc.ExitCode -ne 0) {
                $tail = (Get-LogTail -Path $buildErr -Lines 15) + [Environment]::NewLine + (Get-LogTail -Path $buildOut -Lines 15)
                throw "文枢后端构建失败（退出码 $($buildProc.ExitCode)）。日志：$buildOut；$buildErr`n$tail"
            }
            $jarInfo = Get-WenshuBackendJarInfo -WenshuRoot $resolvedWenshu
            if (-not $jarInfo.JarPath) { throw "构建完成但未找到 backend/target/backend-*.jar。请检查 $buildOut。" }
            Write-JointOk "文枢后端构建完成：$($jarInfo.JarPath)"
        }
        $ctx.WenshuJarPath = $jarInfo.JarPath
        $ctx.WenshuJarNeedsBuild = $false

        $plans = Build-JointRunPlans -Context $ctx
        $state = [ordered]@{
            version         = 1
            startedAt       = [DateTime]::UtcNow.ToString('o')
            host            = $script:JointHost
            smartLessonRoot = $smartRoot
            wenshuRoot      = $resolvedWenshu
            campBackendMode = $CampBackendMode
            bindingsFile    = $resolvedBindings
            stateDir        = $stateDirResolved
            services        = @()
        }

        foreach ($plan in $plans) {
            Write-JointStep "正在启动 $($plan.Title)（端口 $($plan.Port)）..."
            $startedInfo = Start-JointPlanProcess -Plan $plan -LogDirectory $logDir
            $rootTicks = Get-ProcessStartTicksSafe $startedInfo.Process
            $record = New-ServiceRecord -Plan $plan -StartedInfo $startedInfo -RootTicks $rootTicks
            $state.services = @($state.services) + @($record)
            $startedServices.Add($record)
            Write-JointState -StateDir $stateDirResolved -State $state
            try {
                $status = Wait-JointServiceReady -Plan $plan -Process $startedInfo.Process -OutLog $startedInfo.OutLog -ErrLog $startedInfo.ErrLog -Timeout $TimeoutSeconds
            } catch {
                throw "$($_.Exception.Message)（日志：$($startedInfo.ErrLog)；$($startedInfo.OutLog)）"
            }
            $tree = Get-JointProcessTree -RootPid $startedInfo.Process.Id -RootStartTicks $rootTicks
            $record.processes = @($tree | ForEach-Object {
                    [ordered]@{ pid = [int]$_.ProcessId; name = [string]$_.Name; startTicks = [long]$_.StartTicks; parentPid = [int]$_.ParentProcessId; isRoot = [bool]$_.IsRoot }
                })
            $record.readyAt = [DateTime]::UtcNow.ToString('o')
            Write-JointState -StateDir $stateDirResolved -State $state
            Write-JointOk "$($plan.Title) 已就绪：$($plan.ReadyUrl)（HTTP $status，PID $($startedInfo.Process.Id)）"
        }

        if (-not $NoBrowser) {
            try { Start-Process 'http://127.0.0.1:5173' } catch { Write-JointWarn "无法自动打开浏览器：$($_.Exception.Message)。请手动打开 http://127.0.0.1:5173" }
        }

        Write-Host ''
        Write-JointOk '联合服务已全部就绪（后台隐藏窗口运行）。'
        Write-Host '  文枢（教师端，默认打开）: http://127.0.0.1:5173'
        Write-Host '  文枢后端 API            : http://127.0.0.1:8080'
        Write-Host '  星火营地（学生端）      : http://127.0.0.1:3000'
        Write-Host '  营地后端 API            : http://127.0.0.1:8081/practical-training'
        Write-Host "  状态文件                : $(Get-StateFilePath $stateDirResolved)"
        Write-Host "  日志目录                : $logDir"
        if ($DemoEntry) {
            $entry = Join-Path $PSScriptRoot 'Demo.ps1'
            Write-Host ('  停止命令                : pwsh -NoProfile -File "{0}" Stop' -f $entry)
            Write-Host ('  自检命令                : pwsh -NoProfile -File "{0}" Check -MavenCmd "{1}"' -f $entry, $ctx.MavenCmd)
        } else {
            Write-Host ('  停止命令                : pwsh -NoProfile -File "{0}" -StateDir "{1}"' -f (Join-Path $PSScriptRoot 'Stop-Joint.ps1'), $stateDirResolved)
            Write-Host ('  自检命令                : pwsh -NoProfile -File "{0}" -BindingsFile "{1}" -StateDir "{2}" -WenshuRoot "{3}" -Live' -f (Join-Path $PSScriptRoot 'Test-Joint.ps1'), $resolvedBindings, $stateDirResolved, $resolvedWenshu)
        }
        Write-Host ''
        return 0
    } catch {
        Write-JointFail $_.Exception.Message
        if ($startedServices.Count -gt 0 -and -not $DryRun) {
            Write-JointStep '启动未完成，正在回收本次已启动的进程...'
            for ($i = $startedServices.Count - 1; $i -ge 0; $i--) {
                $svc = $startedServices[$i]
                try {
                    $res = Stop-JointServiceProcesses -Service $svc
                    foreach ($p in $res.Stopped) { Write-JointStep "已回收 $($svc.title)：PID $($p.ProcessId) $($p.Name)" }
                    foreach ($p in $res.Failed) { Write-JointFail "回收失败 $($svc.title)：PID $($p.ProcessId) $($p.Name)（$($p.Reason)）" }
                } catch {
                    Write-JointFail "回收 $($svc.title) 时出错：$($_.Exception.Message)"
                }
            }
            if ($null -ne $stateDirResolved) { try { Remove-JointState $stateDirResolved } catch { } }
            Write-JointStep '已清理本次启动状态并回收已启动进程（未触碰非本次启动的进程）。'
        }
        $exitCode = 1
    } finally {
        Exit-JointLock $mutex
    }
    return $exitCode
}

function Invoke-JointSelfTest {
    [CmdletBinding()]
    param(
        [string]$SmartLessonRootOverride,
        [string]$WenshuRootOverride,
        [string]$BindingsFile,
        [ValidateSet('Demo', 'ConfiguredDb')][string]$CampBackendMode = 'Demo',
        [string]$StateDirOverride,
        [string]$MavenCmdOverride,
        [string]$JavaCmdOverride,
        [switch]$Live,
        [switch]$SkipDbCheck
    )
    $ErrorActionPreference = 'Stop'
    $checks = [System.Collections.Generic.List[object]]::new()

    foreach ($name in @('JointCommon.ps1', 'Start-Joint.ps1', 'Stop-Joint.ps1', 'Test-Joint.ps1')) {
        $path = Join-Path $PSScriptRoot $name
        if (-not (Test-Path -LiteralPath $path -PathType Leaf)) {
            Add-JointCheck $checks "脚本解析 $name" 'FAIL' "文件不存在：$path"
            continue
        }
        $tokens = $null
        $parseErrors = $null
        [void][System.Management.Automation.Language.Parser]::ParseFile($path, [ref]$tokens, [ref]$parseErrors)
        if ($parseErrors -and @($parseErrors).Count -gt 0) {
            $first = @($parseErrors)[0]
            Add-JointCheck $checks "脚本解析 $name" 'FAIL' ("第 $($first.Extent.StartLineNumber) 行：" + $first.Message)
        } else {
            Add-JointCheck $checks "脚本解析 $name" 'PASS' 'PowerShell 语法解析通过'
        }
    }

    $ctx = Get-JointPreflightContext -SmartLessonRootOverride $SmartLessonRootOverride -WenshuRootOverride $WenshuRootOverride -BindingsFile $BindingsFile -CampBackendMode $CampBackendMode -MavenCmdOverride $MavenCmdOverride -JavaCmdOverride $JavaCmdOverride -StateDirOverride $StateDirOverride -SkipDbCheck:$SkipDbCheck -SkipPortChecks:$Live
    foreach ($c in $ctx.Checks) { $checks.Add($c) }

    $bindingsForContract = if ($ctx.BindingsFile) { $ctx.BindingsFile } else { '<未提供>' }
    $contract = Get-JointContractEnv -BindingsFile $bindingsForContract
    $contractOk = ($contract['camp-backend']['COURSEWEAVE_ENABLED'] -eq 'true') -and
        ($contract['camp-backend']['COURSEWEAVE_BASE_URL'] -eq 'http://127.0.0.1:8080') -and
        ($contract['camp-backend']['AGENTIC_MODE'] -eq 'mock') -and
        ($contract['camp-frontend']['VUE_APP_COURSEWEAVE_URL'] -eq 'http://127.0.0.1:5173') -and
        ($contract['camp-frontend']['STUDENT_API_TARGET'] -eq 'http://127.0.0.1:8081') -and
        ($contract['wenshu-frontend']['VITE_CAMP_URL'] -eq 'http://127.0.0.1:3000') -and
        ($contract['wenshu-frontend']['CAMP_API_TARGET'] -eq 'http://127.0.0.1:8081') -and
        ($contract['wenshu-frontend']['COURSE_PROXY'] -eq 'http://127.0.0.1:8080')
    if ($contractOk) {
        Add-JointCheck $checks '环境变量契约' 'PASS' 'COURSEWEAVE_ENABLED/BASE_URL/BINDINGS_FILE、AGENTIC_MODE=mock、VUE_APP_COURSEWEAVE_URL、STUDENT_API_TARGET、VITE_CAMP_URL、CAMP_API_TARGET、COURSE_PROXY 与固定端口一致'
    } else {
        Add-JointCheck $checks '环境变量契约' 'FAIL' '内置环境变量契约与统一端口不一致'
    }

    if ($Live) {
        $stateDirResolved = Resolve-StateDir $StateDirOverride
        try {
            $state = Read-JointState $stateDirResolved
            if ($null -eq $state) {
                Add-JointCheck $checks '运行状态' 'FAIL' "未找到状态文件：$(Get-StateFilePath $stateDirResolved)。请先运行 Start-Joint.ps1。"
            } else {
                $liveness = Get-JointStateLiveness $state
                if ($liveness.Running) {
                    Add-JointCheck $checks '运行状态' 'PASS' ("本次启动的进程存活：" + ($liveness.Details -join '、'))
                } else {
                    Add-JointCheck $checks '运行状态' 'FAIL' '状态文件存在，但记录的服务进程均未存活（可能已退出或已被停止）。'
                }
            }
        } catch {
            Add-JointCheck $checks '运行状态' 'FAIL' $_.Exception.Message
        }
        foreach ($entry in $script:JointReadyUrls.GetEnumerator()) {
            $url = [string]$entry.Value
            $code = Invoke-JointHttpProbe -Url $url -TimeoutSec 3
            if ($null -ne $code) {
                Add-JointCheck $checks "服务探测 $($entry.Key)" 'PASS' "$url 返回 HTTP $code"
            } else {
                Add-JointCheck $checks "服务探测 $($entry.Key)" 'FAIL' "$url 无 HTTP 响应"
            }
        }
    }

    Write-JointCheckReport -Checks $checks
    $failCount = @($checks | Where-Object { $_.Status -eq 'FAIL' }).Count
    $warnCount = @($checks | Where-Object { $_.Status -eq 'WARN' }).Count
    if ($failCount -eq 0) {
        Write-JointOk ("针对性自检通过：通过 " + @($checks | Where-Object { $_.Status -eq 'PASS' }).Count + " 项，警告 $warnCount 项。")
        return 0
    }
    Write-JointFail "针对性自检未通过：失败 $failCount 项，警告 $warnCount 项。"
    return 1
}
