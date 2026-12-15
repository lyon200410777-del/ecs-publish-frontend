import { createHash } from 'node:crypto';
import { execFileSync } from 'node:child_process';
import { cpSync, existsSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = dirname(fileURLToPath(import.meta.url));
const rootDir = resolve(__dirname, '..');
const srcDir = resolve(rootDir, 'src');
const distDir = resolve(rootDir, 'dist');
const assetsDir = resolve(distDir, 'assets');

function runGit(args) {
  try {
    return execFileSync('git', args, {
      cwd: rootDir,
      encoding: 'utf8',
      stdio: ['ignore', 'pipe', 'ignore']
    }).trim();
  } catch {
    return '';
  }
}

function sha256Short(content) {
  return createHash('sha256').update(content).digest('hex').slice(0, 8);
}

function readVersion() {
  if (process.env.APP_VERSION && process.env.APP_VERSION.trim()) {
    return process.env.APP_VERSION.trim().replace(/^v/, '');
  }
  const versionFile = resolve(rootDir, 'VERSION');
  if (existsSync(versionFile)) {
    const raw = readFileSync(versionFile, 'utf8').trim();
    if (raw) return raw.replace(/^v/, '');
  }
  const pkg = JSON.parse(readFileSync(resolve(rootDir, 'package.json'), 'utf8'));
  return pkg.version || '1.0.0';
}

function build() {
  rmSync(distDir, { recursive: true, force: true });
  mkdirSync(assetsDir, { recursive: true });

  const cssContent = readFileSync(resolve(srcDir, 'styles.css'), 'utf8');
  const jsContent = readFileSync(resolve(srcDir, 'app.js'), 'utf8');
  const htmlTemplate = readFileSync(resolve(srcDir, 'index.html'), 'utf8');

  const cssHash = sha256Short(cssContent);
  const jsHash = sha256Short(jsContent);
  const cssFileName = `styles.${cssHash}.css`;
  const jsFileName = `app.${jsHash}.js`;

  writeFileSync(resolve(assetsDir, cssFileName), cssContent, 'utf8');
  writeFileSync(resolve(assetsDir, jsFileName), jsContent, 'utf8');
  cpSync(resolve(srcDir, 'favicon.svg'), resolve(distDir, 'favicon.svg'));

  const htmlOutput = htmlTemplate
    .replace('./styles.css', `./assets/${cssFileName}`)
    .replace('./app.js', `./assets/${jsFileName}`);

  writeFileSync(resolve(distDir, 'index.html'), htmlOutput, 'utf8');

  const version = readVersion();
  const gitSha = process.env.GIT_SHA || runGit(['rev-parse', 'HEAD']) || 'unknown';
  const gitShortSha = gitSha !== 'unknown' ? gitSha.slice(0, 7) : 'unknown';
  const gitBranch = process.env.GIT_BRANCH || runGit(['rev-parse', '--abbrev-ref', 'HEAD']) || 'main';
  const gitTag =
    process.env.GIT_TAG ||
    runGit(['describe', '--tags', '--exact-match']) ||
    `release-v${version}`;
  const commitMessage =
    process.env.COMMIT_MESSAGE ||
    runGit(['log', '-1', '--pretty=%s']) ||
    `Release v${version}`;
  const buildSource = process.env.BUILD_SOURCE || (process.env.GITHUB_ACTIONS ? 'GitHub Actions' : 'Alibaba Cloud ACR');
  const buildTime = process.env.BUILD_TIME || new Date().toISOString();

  const buildInfo = {
    appName: 'ecs-publish-frontend',
    version,
    gitTag,
    gitBranch,
    gitSha,
    gitShortSha,
    commitMessage,
    buildSource,
    buildTime,
    repoUrl: 'https://github.com/lyon200410777-del/ecs-publish-frontend',
    acr: {
      repository: process.env.ACR_REPOSITORY || 'hejingyuecs/ecs001',
      triggerRule: 'release-v$version',
      imageTag: version
    },
    runtime: {
      target: 'Alibaba Cloud ECS (2C2G)',
      container: 'nginxinc/nginx-unprivileged:1.27-alpine',
      port: 8080,
      memoryLimit: '64m',
      cpuLimit: '0.25'
    },
    assets: {
      css: `assets/${cssFileName}`,
      js: `assets/${jsFileName}`
    }
  };

  writeFileSync(resolve(distDir, 'build-info.json'), `${JSON.stringify(buildInfo, null, 2)}\n`, 'utf8');

  console.log(`Built dist/ successfully -> v${version} (${cssFileName}, ${jsFileName})`);
}

build();
