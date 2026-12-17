import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { readFileSync, readdirSync } from 'node:fs'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = fileURLToPath(new URL('../', import.meta.url))
const excluded = new Set(['.git', '.agents', '.codex', '.aws', '.cache', 'node_modules', 'target', 'dist',
  'coverage', 'deploy/data', 'backend/uploads'])

function opsFiles(dir = '') {
  return readdirSync(join(root, dir), { withFileTypes: true }).flatMap(entry => {
    const path = dir ? dir + '/' + entry.name : entry.name
    if (entry.isDirectory() && !excluded.has(entry.name) && !excluded.has(path)) return opsFiles(path)
    if (!entry.isFile()) return []
    return /^(?:\.dockerignore|Dockerfile|VERSION|mvnw)$|\.(?:sh|ya?ml|cnf)$/.test(entry.name)
      || (dir === 'deploy' && entry.name.endsWith('.example'))
      || path.startsWith('content/scripts/') ? [path] : []
  })
}

const files = opsFiles()
const scripts = files.filter(file => file.endsWith('.sh') || file.startsWith('content/scripts/'))
const text = new Map()
for (const file of files) {
  const source = readFileSync(join(root, file), 'utf8')
  assert(!source.includes('\r'), file + ' 必须使用 LF 换行')
  text.set(file, source)
}
const deployFiles = ['deploy/docker-compose.yml', 'deploy/deploy.sh', 'deploy/rollback.sh', 'deploy/backup-mysql.sh',
  'deploy/restore-mysql.sh', 'deploy/.env.example', 'deploy/nginx-host.conf.example']
for (const file of ['.dockerignore', 'Dockerfile', 'VERSION', 'backend/mvnw', '.github/workflows/ci.yml',
  'deploy/mysql/my.cnf', ...deployFiles]) {
  assert(text.has(file), '缺少 ' + file)
}
assert(!text.has('deploy/backup-sqlite.sh'), '请移除旧版 SQLite 备份脚本')

// 后匹配的规则优先，先排除本机配置和数据，最后只放行这 7 个文件。
const rules = text.get('.dockerignore').split('\n').map(line => line.trim()).filter(line => line && !line.startsWith('#'))
const defaults = rules.slice(0, -deployFiles.length)
const lastInclude = defaults.findLastIndex(rule => rule.startsWith('!'))
for (const pattern of ['deploy', 'deploy/data', 'deploy/mysql', '**/.env*', '**/.runtime.env*']) {
  assert(defaults.lastIndexOf(pattern) > lastInclude, '.dockerignore 必须排除 ' + pattern)
}
assert.deepEqual(rules.slice(-deployFiles.length).sort(), deployFiles.map(file => '!' + file).sort(),
  '.dockerignore 末尾只能放行指定的 7 个发布文件')

const instructions = text.get('Dockerfile').replace(/\\\n\s*/g, ' ').split('\n').map(line => line.trim())
const runtime = instructions.findLastIndex(line => /^FROM\s/i.test(line))
const user = instructions.indexOf('USER 10001:10001', runtime)
const copies = instructions.filter(line => /^(?:COPY|ADD)\s+.*\bdeploy\b/i.test(line))
assert.deepEqual(copies.sort(), deployFiles.map(file => 'COPY ' + file + ' /opt/deploy/').sort(),
  'Dockerfile 必须逐个复制指定文件，不能复制整个 deploy/ 或使用通配符')
for (const line of copies) {
  const index = instructions.indexOf(line)
  assert(index > runtime && index < user, '必须在运行阶段切换用户前执行 ' + line)
}

const version = text.get('VERSION').trim()
const number = '(?:0|[1-9][0-9]*)'
const pre = '(?:' + number + '|[0-9A-Za-z-]*[A-Za-z-][0-9A-Za-z-]*)'
const semver = new RegExp('^' + number + '\\.' + number + '\\.' + number
  + '(?:-' + pre + '(?:\\.' + pre + ')*)?(?:\\+[0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*)?$')
assert(semver.test(version), 'VERSION 需要有效的 SemVer 版本号，当前为 ' + version)
const pom = readFileSync(join(root, 'backend/pom.xml'), 'utf8')
assert.equal(pom.match(/<\/parent>[\s\S]*?<version>([^<]+)<\/version>/)?.[1], version,
  'backend/pom.xml 项目版本需要与 VERSION 一致')

const compose = text.get('deploy/docker-compose.yml')
const services = compose.match(/^services:\n([\s\S]*?)(?=^\S|(?![\s\S]))/m)?.[1] ?? ''
assert.deepEqual([...services.matchAll(/^ {2}([^#\s][^:\n]*):/gm)].map(match => match[1]), ['app'],
  'Compose 只能包含 app 服务')
const app = services.match(/^ {2}app:\n([\s\S]*?)(?=^ {2}\S|(?![\s\S]))/m)[1]
assert.deepEqual([...app.matchAll(/^    network_mode:[ \t]*(.*)$/gm)].map(match => match[1]), ['bridge'],
  'Compose app 必须使用 bridge 网络模式')
const expectedVersion = version.replace(/[.*+?^=()|[\]\\]/g, '\\$&')
for (const field of [
  new RegExp('^    image: \\$\\{ACR_IMAGE_REPO\\}:\\$\\{IMAGE_TAG:-' + expectedVersion + '\\}$', 'm'),
  /^    extra_hosts: \["host\.docker\.internal:host-gateway"\]$/m,
  /^    ports: \["\$\{BIND_ADDR:-127\.0\.0\.1}:\$\{HOST_PORT:-8080}:8080"\]$/m,
  /^    mem_limit: 576m$/m,
  /^    read_only: true$/m,
  /^    tmpfs: \["\/tmp:size=64m,noexec,nosuid,nodev"\]$/m,
  /^      APP_REQUIRE_HTTPS_ORIGIN: "\$\{APP_REQUIRE_HTTPS_ORIGIN:-true\}"$/m,
  /^    security_opt: \[no-new-privileges:true\]$/m,
  /^    cap_drop: \[ALL\]$/m,
  /^    volumes: \["\.\/data\/uploads:\/data\/uploads"\]$/m,
  /^    healthcheck:\n      test: .*\/healthz/m,
  /^    logging:\n      driver: json-file\n      options:\n        max-size: "10m"\n        max-file: "3"$/m,
]) {
  assert(field.test(app), 'Compose app 缺少配置 ' + field)
}
assert(!/^networks:/m.test(compose) && !/^    (?:networks|depends_on):/m.test(app),
  'Compose app 直接使用 Docker 默认网桥')

const shell = text.get('deploy/deploy.sh').replace(/^\s*#.*$/gm, '')
for (const path of ['/healthz', '/api/v1/readyz', '/build-info.json', '/api/v1/internal/releases']) {
  assert(shell.includes(path), 'deploy.sh 缺少 ' + path)
}
assert(shell.includes('ENV_FILE=.runtime.env') && shell.includes('--env-file "$ENV_FILE"'),
  'Compose 发布必须使用 .runtime.env')
assert(shell.includes('up -d --remove-orphans --pull never app'), '发布和回滚必须限定为 app')

const envPath = String.raw`["']?(?:(?:[^\s]*\/)?\.env|\$\{?ENV_FILE\}?)["']?(?=\s|[;&|]|$)`
const envWrite = new RegExp(String.raw`(?:>>?\s*${envPath}|\b(?:tee|mv|cp|rm|touch|install|sed\s+-\S*i\S*)\s+(?:\S+\s+)*${envPath})`)
for (const line of shell.split('\n')) {
  assert(!envWrite.test(line), 'deploy.sh 不得改写 .env，命中 ' + line.trim())
}

const candidates = ['bash']
if (process.platform === 'win32' && process.env.ProgramFiles) {
  candidates.push(join(process.env.ProgramFiles, 'Git', 'bin', 'bash.exe'))
}
const bash = candidates.find(bin => spawnSync(bin, ['--version'], { stdio: 'ignore' }).status === 0)
if (bash) {
  for (const file of scripts) {
    const result = spawnSync(bash, ['-n', file], { cwd: root, stdio: 'inherit' })
    if (result.error) throw result.error
    assert.equal(result.status, 0, 'bash -n 失败，文件为 ' + file)
  }
  console.log('bash -n 通过，共 ' + scripts.length + ' 个脚本')
} else {
  console.warn('未找到可用的 Bash，跳过 bash -n')
}
console.log('运维检查通过，版本 ' + version + '，' + files.length + ' 个文件均使用 LF')
