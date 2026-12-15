const PIPELINE_STAGES = [
  {
    id: 'source',
    index: '01',
    name: 'GitHub Tag 发版',
    short: 'release-v$version',
    runner: 'GitHub · ecs-publish-frontend',
    summary:
      '开发提交合并至 main 后，通过语义化版本号与规范 Git Tag（如 release-v1.0.0）正式触发版本构建，实现日常提交与生产发版的清晰隔离。',
    steps: [
      '更新根目录 VERSION 文件并提交变更至 main 分支',
      '创建附注标签：git tag -a release-v1.0.0 -m "Release v1.0.0"',
      '推送标签至远端：git push origin release-v1.0.0，自动触发 ACR 构建规则'
    ],
    guards: [
      '仅匹配 release-v$version 规则的 Tag 才会触发生产镜像构建',
      '.gitattributes 强制 LF 行尾，避免 Windows/Linux 跨平台脚本报错',
      '版本号随源码统一入库，保证源码与容器产物严格一一对应'
    ]
  },
  {
    id: 'ci',
    index: '02',
    name: 'CI 质量门禁',
    short: 'Lint · Test · Smoke',
    runner: 'GitHub Actions · Node 20',
    summary:
      '每次 Push、Pull Request 与 Tag 推送都会在 GitHub Actions 自动执行静态审计、单元测试及真实的 Docker 容器冒烟测试，提前拦截缺陷。',
    steps: [
      'npm run lint：JS 语法校验、Dockerfile / Nginx / Compose 配置与 LF 规范审计',
      'npm test：运行 Node 原生单元测试验证构建产物与 build-info.json 结构',
      'CI 本地构建 /Dockerfile 并起容器 curl 验证 /healthz 与 /build-info.json'
    ],
    guards: [
      '零外部 npm 运行时依赖，构建稳定快速且无供应链风险',
      '提前验证根目录 /Dockerfile 可用性，确保阿里云 ACR 构建不踩坑',
      'PR 阶段即可暴露 Nginx 配置或静态资源引用错误'
    ]
  },
  {
    id: 'acr',
    index: '03',
    name: '阿里云 ACR 自动构建',
    short: 'hejingyuecs/ecs001',
    runner: 'Alibaba Cloud ACR (Overseas)',
    summary:
      '阿里云 ACR 监听 GitHub release-v$version 标签后，自动启用海外构建机读取根目录 /Dockerfile，利用构建缓存完成多阶段打包并推送 $version 镜像。',
    steps: [
      '匹配触发规则 release-v$version，提取版本号 $version 作为镜像 Tag',
      'Stage 1 (node:20-alpine) 生成带内容哈希的静态产物与 build-info.json',
      'Stage 2 (nginx-unprivileged:1.27-alpine) 封装 ~20MB 极简镜像并入库 hejingyuecs/ecs001:$version'
    ],
    guards: [
      '开启 ACR 海外机器构建与缓存，解决拉取 GitHub/Docker Hub 慢与超时问题',
      '镜像标签与版本一一绑定且不可变，支持任意历史版本精准回溯',
      '无需传递外部构建参数即可独立完成构建（原生适配 ACR 控制台自动构建）'
    ]
  },
  {
    id: 'deploy',
    index: '04',
    name: 'ECS 2C2G 部署',
    short: 'Docker Compose',
    runner: 'Alibaba Cloud ECS (2C2G)',
    summary:
      '2C2G 公网 ECS 不承担任何编译构建负载，仅从阿里云 ACR 拉取目标版本镜像，通过 Docker Compose 以受控资源配额执行容器更新。',
    steps: [
      '记录当前线上稳定版本至 .last_good_tag，防止故障后丢失回滚基线',
      'docker compose pull 拉取 hejingyuecs/ecs001:$version（同地域可走 ACR VPC 内网加速）',
      'docker compose up -d --remove-orphans 以非 Root Nginx 容器启动新版本'
    ],
    guards: [
      '显式限制容器资源：mem_limit 64m、cpus 0.25，避免低配主机 OOM',
      '配置 json-file 日志轮转（10m x 3），防止长期运行写满系统盘',
      '部署目录隔离在 /opt/ecs-publish-frontend，支持自定义 HOST_PORT'
    ]
  },
  {
    id: 'verify',
    index: '05',
    name: '健康探针与自动回滚',
    short: '/healthz · Rollback',
    runner: 'deploy.sh & rollback.sh',
    summary:
      '新容器启动后自动轮询 /healthz 健康状态并核对 /build-info.json 版本号；一旦校验异常立即自动回滚至上一稳定镜像，同时保留一键手动回滚能力。',
    steps: [
      '轮询探测 http://127.0.0.1:${HOST_PORT}/healthz，验证服务正常返回 200 ok',
      '核对 /build-info.json 中 version 字段与目标发布版本一致',
      '验证通过后自动清理多余旧镜像；验证失败则自动恢复 .last_good_tag'
    ],
    guards: [
      '容器内置 Docker HEALTHCHECK，宿主机可实时观测容器健康状态',
      '支持在 ECS 上执行 bash rollback.sh 秒级回退上一版或指定历史版本',
      '自动保留当前与上一稳定镜像，保证断网或仓库异常时仍可本地秒级回滚'
    ]
  }
];

const state = {
  activeStageId: 'acr',
  manifest: null,
  probeCount: 0
};

function $(id) {
  return document.getElementById(id);
}

function formatShanghaiTime(isoString) {
  if (!isoString) return '--';
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return isoString;
  const formatted = new Intl.DateTimeFormat('zh-CN', {
    timeZone: 'Asia/Shanghai',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false
  }).format(date);
  return `${formatted} (UTC+8)`;
}

function formatRelativeAge(isoString) {
  if (!isoString) return '--';
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return '--';
  const diffSec = Math.max(0, Math.floor((Date.now() - date.getTime()) / 1000));
  if (diffSec < 60) return `${diffSec}s ago`;
  if (diffSec < 3600) return `${Math.floor(diffSec / 60)}m ago`;
  if (diffSec < 86400) return `${Math.floor(diffSec / 3600)}h ago`;
  return `${Math.floor(diffSec / 86400)}d ago`;
}

function renderPipelineTabs() {
  const track = $('pipeline-track');
  track.innerHTML = '';

  PIPELINE_STAGES.forEach((stage) => {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'stage-btn';
    btn.setAttribute('role', 'tab');
    btn.setAttribute('aria-selected', String(stage.id === state.activeStageId));
    btn.dataset.stageId = stage.id;
    btn.innerHTML = `
      <span class="stage-btn-top">
        <span>STAGE ${stage.index}</span>
        <span class="stage-status">● ACTIVE</span>
      </span>
      <span class="stage-btn-name">${stage.name}</span>
      <span class="stage-btn-meta">${stage.short}</span>
    `;
    btn.addEventListener('click', () => {
      state.activeStageId = stage.id;
      renderPipelineTabs();
      renderStageDetail();
    });
    track.appendChild(btn);
  });
}

function renderStageDetail() {
  const stage = PIPELINE_STAGES.find((s) => s.id === state.activeStageId) || PIPELINE_STAGES[0];
  $('detail-kicker').textContent = `STAGE ${stage.index} · ${stage.short.toUpperCase()}`;
  $('detail-title').textContent = stage.name;
  $('detail-runner').textContent = stage.runner;
  $('detail-summary').textContent = stage.summary;

  const stepsList = $('detail-steps');
  stepsList.innerHTML = '';
  stage.steps.forEach((item) => {
    const li = document.createElement('li');
    li.textContent = item;
    stepsList.appendChild(li);
  });

  const guardsList = $('detail-guards');
  guardsList.innerHTML = '';
  stage.guards.forEach((item) => {
    const li = document.createElement('li');
    li.textContent = item;
    guardsList.appendChild(li);
  });
}

function renderManifest(info) {
  state.manifest = info;
  const version = info.version || '1.0.0';
  const acrRepo = info.acr?.repository || 'hejingyuecs/ecs001';

  $('kpi-version').textContent = `v${version}`;
  $('kpi-acr-image').textContent = `ACR: ${acrRepo}:${version}`;
  $('kpi-acr-image').title = `${acrRepo}:${version}`;
  $('kpi-tag-rule').textContent = info.acr?.triggerRule || 'release-v$version';

  const gitRef = info.gitTag || (info.gitShortSha && info.gitShortSha !== 'unknown' ? info.gitShortSha : `release-v${version}`);
  $('kpi-git-ref').textContent = gitRef;

  const commitMsg = info.commitMessage || `Release v${version} via Alibaba Cloud ACR`;
  $('kpi-commit-msg').textContent = commitMsg;
  $('kpi-commit-msg').title = commitMsg;

  if (info.repoUrl && info.gitSha && info.gitSha !== 'unknown') {
    $('kpi-commit-link').href = `${info.repoUrl}/commit/${info.gitSha}`;
    $('kpi-commit-link').textContent = '查看提交 ↗';
  } else if (info.repoUrl) {
    $('kpi-commit-link').href = `${info.repoUrl}/releases/tag/release-v${version}`;
    $('kpi-commit-link').textContent = '查看标签 ↗';
  }

  $('kpi-build-source').textContent = info.buildSource || 'ACR';
  $('kpi-build-age').textContent = formatRelativeAge(info.buildTime);
  $('kpi-build-time').textContent = formatShanghaiTime(info.buildTime);

  if (info.runtime) {
    $('footer-runtime').textContent =
      `ACR: ${acrRepo}:${version} · Target: ${info.runtime.target} · Limit ${info.runtime.memoryLimit} / ${info.runtime.cpuLimit} CPU`;
  }

  $('manifest-json').textContent = JSON.stringify(info, null, 2);
}

async function loadManifest() {
  try {
    const response = await fetch(`/build-info.json?t=${Date.now()}`, { cache: 'no-store' });
    if (!response.ok) {
      throw new Error(`HTTP ${response.status}`);
    }
    const data = await response.json();
    renderManifest(data);
  } catch (err) {
    $('manifest-json').textContent = `无法读取 /build-info.json (${err.message})。\n提示：请通过 npm run build && npm run preview 或 Docker 容器访问本页面。`;
  }
}

async function probeHealth() {
  const pill = $('health-pill');
  const pillText = $('health-pill-text');
  const httpChip = $('kpi-http-code');
  const latencyEl = $('kpi-latency');
  const probeMeta = $('kpi-probe-meta');

  pill.dataset.state = 'checking';
  pillText.textContent = 'PROBING /healthz...';

  const start = performance.now();
  try {
    const response = await fetch(`/healthz?t=${Date.now()}`, { cache: 'no-store' });
    const elapsed = Math.max(1, Math.round(performance.now() - start));
    const body = (await response.text()).trim();
    state.probeCount += 1;

    if (response.ok) {
      pill.dataset.state = 'ok';
      pillText.textContent = `HEALTHY · ${response.status} · ${elapsed}ms`;
      httpChip.textContent = `${response.status} ${body.toUpperCase() || 'OK'}`;
      httpChip.className = 'tag-chip tag-chip-ok';
      latencyEl.textContent = `${elapsed} ms`;
      const nowStr = new Intl.DateTimeFormat('zh-CN', {
        hour: '2-digit',
        minute: '2-digit',
        second: '2-digit',
        hour12: false
      }).format(new Date());
      probeMeta.textContent = `第 ${state.probeCount} 次实时探测通过 · ${nowStr}`;
    } else {
      throw new Error(`HTTP ${response.status}`);
    }
  } catch (err) {
    pill.dataset.state = 'error';
    pillText.textContent = 'HEALTH CHECK FAILED';
    httpChip.textContent = 'ERR';
    httpChip.className = 'tag-chip';
    latencyEl.textContent = 'N/A';
    probeMeta.textContent = `探测异常: ${err.message}`;
  }
}

function initTheme() {
  const btn = $('btn-theme');
  const saved = localStorage.getItem('ecs-cicd-theme') || 'dark';
  applyTheme(saved);

  btn.addEventListener('click', () => {
    const next = document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark';
    localStorage.setItem('ecs-cicd-theme', next);
    applyTheme(next);
  });
}

function applyTheme(theme) {
  document.documentElement.dataset.theme = theme;
  $('btn-theme').textContent = theme === 'dark' ? '浅色模式' : '深色模式';
}

function bindCopyActions() {
  $('btn-copy-manifest').addEventListener('click', async () => {
    const btn = $('btn-copy-manifest');
    const text = $('manifest-json').textContent;
    try {
      await navigator.clipboard.writeText(text);
      const prev = btn.textContent;
      btn.textContent = '已复制 ✓';
      setTimeout(() => {
        btn.textContent = prev;
      }, 1600);
    } catch {
      btn.textContent = '复制失败';
    }
  });

  document.querySelectorAll('[data-copy-target]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const targetEl = $(btn.dataset.copyTarget);
      if (!targetEl) return;
      try {
        await navigator.clipboard.writeText(targetEl.textContent.trim());
        const prev = btn.textContent;
        btn.textContent = '已复制 ✓';
        setTimeout(() => {
          btn.textContent = prev;
        }, 1600);
      } catch {
        btn.textContent = '复制失败';
      }
    });
  });
}

function bootstrap() {
  initTheme();
  renderPipelineTabs();
  renderStageDetail();
  bindCopyActions();

  $('btn-recheck').addEventListener('click', () => {
    probeHealth();
    loadManifest();
  });

  loadManifest();
  probeHealth();
}

bootstrap();
