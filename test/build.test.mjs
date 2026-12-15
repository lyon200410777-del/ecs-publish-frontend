import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { existsSync, readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';

const __dirname = dirname(fileURLToPath(import.meta.url));
const rootDir = resolve(__dirname, '..');
const distDir = resolve(rootDir, 'dist');

test('build script produces hashed assets and valid build-info.json', () => {
  execFileSync(process.execPath, [resolve(rootDir, 'scripts/build.mjs')], {
    cwd: rootDir,
    env: {
      ...process.env,
      APP_VERSION: '1.2.3',
      BUILD_SOURCE: 'Alibaba Cloud ACR'
    },
    stdio: 'pipe'
  });

  const indexPath = resolve(distDir, 'index.html');
  const manifestPath = resolve(distDir, 'build-info.json');
  assert.equal(existsSync(indexPath), true, 'dist/index.html must exist');
  assert.equal(existsSync(manifestPath), true, 'dist/build-info.json must exist');
  assert.equal(existsSync(resolve(distDir, 'favicon.svg')), true, 'dist/favicon.svg must exist');

  const manifest = JSON.parse(readFileSync(manifestPath, 'utf8'));
  assert.equal(manifest.appName, 'ecs-publish-frontend');
  assert.equal(manifest.version, '1.2.3');
  assert.equal(manifest.acr.repository, 'hejingyuecs/ecs001');
  assert.equal(manifest.acr.imageTag, '1.2.3');
  assert.equal(manifest.buildSource, 'Alibaba Cloud ACR');
  assert.match(manifest.assets.css, /^assets\/styles\.[0-9a-f]{8}\.css$/);
  assert.match(manifest.assets.js, /^assets\/app\.[0-9a-f]{8}\.js$/);

  assert.equal(existsSync(resolve(distDir, manifest.assets.css)), true, 'hashed css must exist');
  assert.equal(existsSync(resolve(distDir, manifest.assets.js)), true, 'hashed js must exist');

  const html = readFileSync(indexPath, 'utf8');
  assert.equal(html.includes(`./${manifest.assets.css}`), true, 'index.html must reference hashed css');
  assert.equal(html.includes(`./${manifest.assets.js}`), true, 'index.html must reference hashed js');
});

test('deploy shell scripts strictly use LF line endings', () => {
  for (const rel of ['deploy/deploy.sh', 'deploy/rollback.sh']) {
    const text = readFileSync(resolve(rootDir, rel), 'utf8');
    assert.equal(text.includes('\r\n'), false, `${rel} must not contain CRLF`);
  }
});
