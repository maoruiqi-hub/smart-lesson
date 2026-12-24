// Local B demo only. No application database, API key or global Vue CLI needed.
import { spawn, spawnSync } from 'node:child_process'
import { constants, copyFileSync, existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { createServer } from 'node:net'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = dirname(fileURLToPath(import.meta.url))
const front = join(root, 'frontend')
const back = join(root, 'backend')
const demo = join(root, 'docs', '03-产品方案', 'T62-B-演示')
const backendOnly = process.argv.includes('--backend-only')
const host = '127.0.0.1'
const windows = process.platform === 'win32'
// Only fixed command names and flags are passed through cmd.exe on Windows.
function command(name, ...flags) {
  return windows ? [name + ' ' + flags.join(' '), []] : [name, flags]
}
const apiPort = Number(process.env.STUDY_API_PORT || 8081)
const webPort = Number(process.env.STUDY_WEB_PORT || 3000)

function checkPort(port) {
  if (!Number.isInteger(port) || port < 1 || port > 65535) throw new Error('无效端口 ' + port)
  return new Promise((resolve, reject) => {
    const probe = createServer()
    probe.once('error', (err) =>
      reject(new Error('端口 ' + port + ' 无法使用 (' + err.code + ')。请检查是否已启动本项目。'))
    )
    probe.listen(port, host, () => probe.close(resolve))
  })
}

function prepareDemo() {
  mkdirSync(join(back, 'target'), { recursive: true })
  // Only the generated H2 copy needs DEFAULT before PRIMARY KEY and no partial indexes.
  const schema = readFileSync(join(back, 'src/main/resources/schema-kingbase.sql'), 'utf8')
    .replace(/PRIMARY KEY DEFAULT (CAST\(nextval\([^\n]+? AS VARCHAR\(64\)\))/gi, 'DEFAULT $1 PRIMARY KEY')
    .replace(/CREATE UNIQUE INDEX IF NOT EXISTS [^;]+?\sWHERE status = '(?:published|active)';/gi, '')
  writeFileSync(join(back, 'target/study-h2.sql'), schema)
  for (const folder of ['resource/study-demo', 'private-resource/study-demo']) {
    mkdirSync(join(root, folder), { recursive: true })
    for (const name of ['notes.txt', 'slice.mp4']) {
      const source = join(demo, name)
      const dest = join(root, folder, name)
      if (!existsSync(dest)) copyFileSync(source, dest, constants.COPYFILE_EXCL)
      else if (!readFileSync(source).equals(readFileSync(dest)))
        throw new Error('同名文件内容不同，已保留原文件 ' + dest)
    }
  }
}

const settings = {
  server: { address: host, port: apiPort },
  app: { 'performance-indexes': { enabled: false } },
  agentic: { mode: 'mock' },
  spring: {
    devtools: { restart: { enabled: false } },
    h2: { console: { enabled: false } },
    datasource: {
      url: 'jdbc:h2:mem:study_demo;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1',
      'driver-class-name': 'org.h2.Driver',
      username: 'sa',
      password: '',
    },
    sql: {
      init: {
        mode: 'always',
        'schema-locations': 'file:./target/study-h2.sql,classpath:migration-t62-b.sql',
        'data-locations': 'file:./src/test/resources/study-demo.sql',
      },
    },
  },
}

async function main() {
  if (!backendOnly && webPort === apiPort) throw new Error('前后端端口需要不同')
  await checkPort(apiPort)
  if (!backendOnly) await checkPort(webPort)
  const mvn = spawnSync(...command('mvn', '-v'), { shell: windows, encoding: 'utf8' })
  if (mvn.status !== 0) throw new Error('请安装 Maven 和 JDK 17，确认 mvn -v 可用。')
  if (Number(mvn.stdout.match(/Java version: (\d+)/)?.[1]) < 17)
    throw new Error('请将 Maven 的 JAVA_HOME 设为 JDK 17。')
  const vue = join(front, 'node_modules/@vue/cli-service/bin/vue-cli-service.js')
  if (!backendOnly && !existsSync(vue)) {
    console.log('首次启动，正在根据 frontend/package-lock.json 安装依赖…')
    const npm = spawnSync(...command('npm', 'ci', '--no-audit', '--no-fund'), {
      cwd: front,
      shell: windows,
      stdio: 'inherit',
    })
    if (npm.status !== 0) throw new Error('前端依赖安装失败，请检查上方 npm 日志。')
  }
  prepareDemo()
  console.log('正在启动 B 学习中心，使用本机 H2 示例库。按 Ctrl+C 停止。')
  const server = spawn(...command('mvn', '-B', '-ntp', 'spring-boot:run'), {
    cwd: back,
    shell: windows,
    stdio: 'inherit',
    env: { ...process.env, T62_CURRICULUM_URL: '', SPRING_APPLICATION_JSON: JSON.stringify(settings) },
  })
  let client
  let closing = false
  function stop(code) {
    if (closing) return
    closing = true
    process.exitCode = code
    for (const child of [client, server]) {
      if (!child?.pid || child.exitCode != null || child.signalCode != null) continue
      if (windows) spawnSync('taskkill', ['/PID', String(child.pid), '/T', '/F'], { stdio: 'ignore' })
      else child.kill('SIGTERM')
    }
  }
  function watch(child) {
    child.once('error', (err) => {
      console.error(err.message)
      stop(1)
    })
    child.once('exit', (code) => stop(code ?? 1))
  }
  process.once('SIGINT', () => stop(0))
  process.once('SIGTERM', () => stop(0))
  watch(server)
  if (!backendOnly) {
    client = spawn(process.execPath, [vue, 'serve', '--host', host, '--port', String(webPort)], {
      cwd: front,
      stdio: 'inherit',
      env: { ...process.env, STUDY_API_PORT: String(apiPort) },
    })
    watch(client)
    console.log('前后端启动成功后打开 http://' + host + ':' + webPort + '/tower-map?courseId=1')
    console.log('学生示例账号 study7701，密码 StudyDemo7701。点击塔图左侧的「学习中心」。')
  }
}

main().catch((err) => {
  console.error(err.message)
  process.exitCode = 1
})
