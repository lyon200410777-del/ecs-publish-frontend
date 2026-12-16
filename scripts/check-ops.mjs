import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { readFileSync, readdirSync } from 'node:fs'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = fileURLToPath(new URL('../', import.meta.url))
function filesIn(dir, pattern) {
  return readdirSync(join(root, dir), { withFileTypes: true })
    .filter(entry => entry.isFile() && pattern.test(entry.name))
    .map(entry => `${dir}/${entry.name}`)
}

const deploy = filesIn('deploy', /\.(sh|ya?ml|example)$/)
const contentScripts = filesIn('content/scripts', /./)
const scripts = [...deploy.filter(file => file.endsWith('.sh')), ...contentScripts]
const files = ['Dockerfile', 'VERSION', ...deploy, ...contentScripts, ...filesIn('.github/workflows', /\.ya?ml$/)]
const text = new Map()
for (const file of files) {
  const source = readFileSync(join(root, file), 'utf8')
  assert(!source.includes('\r'), `${file}: 请使用 LF 换行`)
  text.set(file, source)
}

const version = text.get('VERSION').trim()
const number = '(?:0|[1-9][0-9]*)'
const pre = `(?:${number}|[0-9A-Za-z-]*[A-Za-z-][0-9A-Za-z-]*)`
const semver = new RegExp(`^${number}\\.${number}\\.${number}(?:-${pre}(?:\\.${pre})*)?(?:\\+[0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*)?$`)
assert(semver.test(version), `VERSION 不是有效的 SemVer 版本号：${version}`)

const compose = text.get('deploy/docker-compose.yml')
for (const field of [
  /^\s*mem_limit:\s*128m\s*$/m,
  /^\s*memswap_limit:\s*128m\s*$/m,
  /^\s*cpus:\s*0\.50?\s*$/m,
  /^\s*read_only:\s*true\s*$/m,
  /^\s*-\s*["']?no-new-privileges:true["']?\s*$/m,
  /^\s*-\s*["']?\.\/data:\/data["']?\s*$/m,
  /^\s*healthcheck:\s*\n\s+test:.*\/healthz/m,
]) {
  assert(field.test(compose), `docker-compose.yml 缺少或配置错误：${field}`)
}

const shell = text.get('deploy/deploy.sh').replace(/^\s*#.*$/gm, '')
for (const path of ['/healthz', '/api/v1/readyz', '/build-info.json']) {
  assert(shell.includes(path), `deploy.sh 缺少探针：${path}`)
}
assert(shell.includes('--env-file .runtime.env'), 'Compose 必须使用 .runtime.env')
// 拦截直接重定向、覆盖、原地编辑和旧版 ENV_FILE 写法，放行 .env 读取及 .runtime.env 写入。
const envPath = String.raw`["']?(?:(?:[^\s]*\/)?\.env|\$\{?ENV_FILE\}?)["']?(?=\s|[;&|]|$)`
const envWrite = new RegExp(String.raw`(?:>>?\s*|\b(?:tee|mv|cp|rm|touch|install|sed\s+-\S*i\S*)\s+(?:\S+\s+)*)${envPath}`)
for (const line of shell.split('\n')) {
  assert(!envWrite.test(line), `deploy.sh 不得改写 .env：${line.trim()}`)
}

// Windows 的 System32\bash.exe 可能只是未启用的 WSL 启动器。
const candidates = ['bash']
if (process.platform === 'win32' && process.env.ProgramFiles) {
  candidates.push(join(process.env.ProgramFiles, 'Git', 'bin', 'bash.exe'))
}
const bash = candidates.find(bin => spawnSync(bin, ['--version'], { stdio: 'ignore' }).status === 0)
if (bash) {
  for (const file of scripts) {
    const result = spawnSync(bash, ['-n', file], { cwd: root, stdio: 'inherit' })
    if (result.error) throw result.error
    assert.equal(result.status, 0, `bash -n 失败：${file}`)
  }
  console.log(`bash -n 通过，共 ${scripts.length} 个脚本`)
} else {
  console.warn('未找到可用的 Bash，跳过 bash -n')
}
console.log(`运维检查通过，版本 ${version}，${files.length} 个文件均为 LF`)
