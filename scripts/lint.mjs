import { execFileSync } from 'node:child_process';
import { existsSync, readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = dirname(fileURLToPath(import.meta.url));
const rootDir = resolve(__dirname, '..');
const errors = [];

function check(condition, message) {
  if (!condition) {
    errors.push(message);
  }
}

function readText(relPath) {
  const fullPath = resolve(rootDir, relPath);
  if (!existsSync(fullPath)) {
    errors.push(`Missing required file: ${relPath}`);
    return '';
  }
  return readFileSync(fullPath, 'utf8');
}

// 1. JS syntax checks
const jsFiles = [
  'src/app.js',
  'scripts/build.mjs',
  'scripts/lint.mjs',
  'scripts/preview.mjs',
  'test/build.test.mjs'
];
for (const file of jsFiles) {
  const fullPath = resolve(rootDir, file);
  if (!existsSync(fullPath)) {
    errors.push(`Missing JS file: ${file}`);
    continue;
  }
  try {
    execFileSync(process.execPath, ['--check', fullPath], { stdio: 'pipe' });
  } catch (err) {
    errors.push(`Syntax error in ${file}: ${err.stderr?.toString() || err.message}`);
  }
}

// 2. package.json & VERSION checks
try {
  const pkg = JSON.parse(readText('package.json'));
  check(Boolean(pkg.scripts?.lint), 'package.json missing lint script');
  check(Boolean(pkg.scripts?.test), 'package.json missing test script');
  check(Boolean(pkg.scripts?.build), 'package.json missing build script');
} catch (err) {
  errors.push(`Invalid package.json: ${err.message}`);
}

const versionRaw = readText('VERSION').trim();
check(/^\d+\.\d+\.\d+([-.+][0-9A-Za-z.-]+)?$/.test(versionRaw), `VERSION must be valid SemVer, got "${versionRaw}"`);

// 3. HTML & CSS sanity checks
const html = readText('src/index.html');
check(html.includes('<!DOCTYPE html>'), 'src/index.html missing DOCTYPE');
check(html.includes('./styles.css'), 'src/index.html must reference ./styles.css');
check(html.includes('./app.js'), 'src/index.html must reference ./app.js');

const css = readText('src/styles.css');
const openBraces = (css.match(/\{/g) || []).length;
const closeBraces = (css.match(/\}/g) || []).length;
check(openBraces > 0 && openBraces === closeBraces, `Unbalanced braces in src/styles.css (${openBraces} vs ${closeBraces})`);

// 4. Container & ECS ops guardrails
const dockerfile = readText('Dockerfile');
check(dockerfile.includes('AS builder'), 'Dockerfile must use multi-stage build (AS builder)');
check(dockerfile.includes('nginxinc/nginx-unprivileged'), 'Dockerfile must use non-root nginxinc/nginx-unprivileged runtime');
check(dockerfile.includes('HEALTHCHECK'), 'Dockerfile must declare HEALTHCHECK');

const nginxConf = readText('docker/nginx.conf');
check(nginxConf.includes('location = /healthz'), 'docker/nginx.conf must expose /healthz endpoint');
check(nginxConf.includes('location = /build-info.json'), 'docker/nginx.conf must configure no-store for /build-info.json');
check(nginxConf.includes('X-Content-Type-Options'), 'docker/nginx.conf must set security headers');

const compose = readText('deploy/docker-compose.yml');
check(compose.includes('mem_limit:'), 'deploy/docker-compose.yml must enforce mem_limit for 2C2G ECS');
check(compose.includes('healthcheck:'), 'deploy/docker-compose.yml must define healthcheck');
check(compose.includes('max-size:'), 'deploy/docker-compose.yml must configure log rotation');

// 5. Enforce LF line endings on shell scripts for Linux ECS compatibility
for (const scriptPath of ['deploy/deploy.sh', 'deploy/rollback.sh']) {
  const content = readText(scriptPath);
  check(!content.includes('\r\n'), `${scriptPath} contains CRLF line endings; Linux scripts must use LF`);
  check(content.startsWith('#!/usr/bin/env bash'), `${scriptPath} must start with #!/usr/bin/env bash`);
}

if (errors.length > 0) {
  console.error('Lint failed:\n' + errors.map((e) => `  - ${e}`).join('\n'));
  process.exit(1);
}

console.log('Lint passed: JS syntax, SemVer, Dockerfile, Nginx, Compose, and Linux LF checks OK.');
