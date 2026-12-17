<script setup lang="ts">
// 坐标都以节点中心为基准。两行中心在 y=100、224，卡片上下边缘各距中心 40。
const nodes = [
  { x: 109, y: 100, w: 182, tone: 1, title: 'GitHub Monorepo', lines: ['ecs-publish-frontend', 'release-v$version'] },
  { x: 109, y: 224, w: 182, tone: 1, title: 'Actions CI 门禁', lines: ['Lint · Test · 脱敏', 'MySQL 全栈冒烟'] },
  { x: 295, y: 100, w: 142, tone: 4, title: 'ACR 构建机', lines: ['海外加速', '三阶段构建'] },
  { x: 493, y: 100, w: 178, tone: 4, title: '阿里云 ACR', lines: ['hejingyuecs/ecs0001', 'SHA-256 Digest'] },
  { x: 493, y: 224, w: 178, tone: 2, title: '国内 CD 链路', lines: ['deploy.sh · VPC 拉取'] },
  { x: 713, y: 100, w: 186, tone: 2, title: '宿主机 Nginx', lines: ['80/443 · Certbot TLS', '反向代理'] },
  { x: 713, y: 224, w: 186, tone: 1, title: 'Spring Boot + Vue 3', lines: ['576m · 127.0.0.1:8080', './data/uploads'] },
  { x: 918, y: 224, w: 172, tone: 4, title: '宿主机 MySQL 8.0', lines: ['仅内网 · 桥接穿透', 'showcase 最小权限'] },
]
</script>

<template>
  <div class="max-w-full overflow-x-auto" tabindex="0" role="region" aria-label="部署拓扑图，可横向滚动">
    <svg class="block w-full min-w-[960px]" viewBox="0 0 1040 364" preserveAspectRatio="xMidYMid meet"
      role="img" aria-label="宿主机 Nginx 转发至 Spring Boot 和 Vue 3，应用通过内网桥接访问宿主机 MySQL 8.0，showcase 账号使用最小权限，回滚仅影响应用">
      <g fill="var(--content)" stroke="var(--border)" stroke-width="1.5">
        <rect x="4" y="4" width="376" height="356" rx="16" />
        <rect x="390" y="4" width="646" height="356" rx="16" />
        <rect x="604" y="44" width="416" height="284" rx="13" fill="var(--chart-2)" fill-opacity=".035" stroke="var(--chart-2)" stroke-opacity=".38" />
      </g>
      <g class="font-mono" font-size="13" font-weight="600" letter-spacing="1">
        <text x="19" y="31" fill="var(--chart-1)">OVERSEAS CI / BUILD</text>
        <text x="405" y="31" fill="var(--chart-2)">ALIBABA CLOUD CHINA · ZERO CROSS-BORDER CD</text>
      </g>
      <g stroke="var(--chart-2)" stroke-width="1.8" fill="none">
        <rect x="903" y="74" width="30" height="12" rx="3" />
        <rect x="903" y="91" width="30" height="12" rx="3" />
        <path d="M908 80h4m-4 17h4" stroke-linecap="round" />
      </g>
      <text x="918" y="128" fill="var(--chart-2)" font-weight="700" font-size="16" text-anchor="middle">ECS 2C2G</text>

      <!-- 每个箭头尖端落在目标边缘，与水平或垂直连线同轴。 -->
      <g stroke-width="2" fill="none">
        <path class="flow-line" stroke="var(--chart-1)" d="M109 140V178M200 100H218M366 100H398" />
        <path class="flow-line" stroke="var(--chart-2)" d="M493 140V178M582 224H614M713 140V178M806 224H826M918 264V282" />
        <path class="flow-line-slow" stroke="var(--chart-3)" d="M713 264C713 330 493 330 493 264" />
      </g>
      <path fill="var(--chart-1)" d="M104 176h10l-5 8ZM216 95v10l8-5ZM396 95v10l8-5Z" />
      <path fill="var(--chart-2)" d="M488 176h10l-5 8ZM612 219v10l8-5ZM708 176h10l-5 8ZM824 219v10l8-5ZM913 280h10l-5 8Z" />
      <path fill="var(--chart-3)" d="M488 272h10l-5-8Z" />

      <g v-for="node in nodes" :key="node.title" :transform="'translate(' + node.x + ' ' + node.y + ')'"
        :color="'var(--chart-' + node.tone + ')'" text-anchor="middle">
        <rect :x="-node.w / 2" y="-40" :width="node.w" height="80" rx="11"
          fill="currentColor" fill-opacity=".065" stroke="currentColor" stroke-opacity=".6" />
        <text :y="node.lines.length === 1 ? -5 : -15" fill="currentColor" font-size="15" font-weight="700">{{ node.title }}</text>
        <text v-for="(line, i) in node.lines" :key="line" :y="node.lines.length === 1 ? 18 : 7 + 19 * i"
          class="font-mono" fill="var(--code-foreground)" font-size="13">{{ line }}</text>
      </g>
      <g text-anchor="middle" font-size="13" font-weight="600">
        <rect x="829" y="288" width="178" height="28" rx="14" fill="var(--chart-4)" fill-opacity=".12" />
        <text x="918" y="307" fill="var(--chart-4)">7天热备 (mysqldump)</text>
        <text x="603" y="346" class="font-mono" fill="var(--chart-3)">↺ Auto-Rollback (App Only)</text>
      </g>
    </svg>
  </div>
</template>
