<template>
  <!-- 极简轨道空间站轮廓：双侧太阳能翼板 + 主桁架 + 居中舱段 + 顶部信标灯，配色随 currentColor 与主题自适应。 -->
  <svg viewBox="-26 -14 52 28" fill="none" aria-hidden="true" class="station-svg">
    <!-- 主桁架 -->
    <line x1="-23" y1="0" x2="23" y2="0" stroke="var(--muted-foreground)" stroke-width="1.2" stroke-linecap="round" />

    <!-- 左右双组太阳能翼板（略带模块色与细格线） -->
    <g fill="currentColor" fill-opacity=".22" stroke="currentColor" stroke-opacity=".75" stroke-width=".85">
      <rect x="-22" y="-9.5" width="5.5" height="7.5" rx=".8" />
      <rect x="-22" y="2" width="5.5" height="7.5" rx=".8" />
      <rect x="-14.5" y="-9.5" width="5.5" height="7.5" rx=".8" />
      <rect x="-14.5" y="2" width="5.5" height="7.5" rx=".8" />
      <rect x="9" y="-9.5" width="5.5" height="7.5" rx=".8" />
      <rect x="9" y="2" width="5.5" height="7.5" rx=".8" />
      <rect x="16.5" y="-9.5" width="5.5" height="7.5" rx=".8" />
      <rect x="16.5" y="2" width="5.5" height="7.5" rx=".8" />
    </g>
    <g stroke="currentColor" stroke-opacity=".35" stroke-width=".5">
      <path d="M-22 -5.8h5.5M-22 5.8h5.5M-14.5 -5.8h5.5M-14.5 5.8h5.5M9 -5.8h5.5M9 5.8h5.5M16.5 -5.8h5.5M16.5 5.8h5.5" />
    </g>

    <!-- 居中加压舱段与对接口 -->
    <rect x="-5.5" y="-2.1" width="11" height="4.2" rx="1.6" fill="var(--code-foreground)" stroke="var(--background)" stroke-width=".6" />
    <rect x="-2.1" y="-6.2" width="4.2" height="12.4" rx="1.6" fill="var(--foreground)" stroke="var(--background)" stroke-width=".6" />
    <line x1="0" y1="6.2" x2="0" y2="9.4" stroke="var(--muted-foreground)" stroke-width=".9" stroke-linecap="round" />

    <!-- 顶部信标灯 -->
    <circle cx="0" cy="-8.6" r="3.2" fill="currentColor" class="station-beacon-halo" />
    <circle cx="0" cy="-8.6" r="1.4" fill="currentColor" />
  </svg>
</template>
