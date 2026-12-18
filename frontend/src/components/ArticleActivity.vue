<script setup lang="ts">
import { computed, ref } from 'vue'
import type { PostActivity } from '../api'

const props = defineProps<{ activity: PostActivity }>()
const selected = ref('')
const weekdays = ['一', '', '三', '', '五', '', '日']

// 服务端已经按北京时间分日。用 UTC 做日历加法，避免读者所在时区挪动日期。
const calendar = computed(() => {
  const { start, through, days } = props.activity
  const counts = new Map(days.map(day => [day.activityDate, day.submissions]))
  const first = Date.parse(start)
  const cells = Array.from({ length: 84 }, (_, i) => {
    const date = new Date(first + i * 86400000).toISOString().slice(0, 10)
    const count = counts.get(date) ?? 0
    return { date, count, label: date + ' · ' + count + ' 次提交' }
  })
  // 第二周已有新月份标签时，省略第一周的补充标签，避免两者挤在一起。
  const showFirstMonth = cells[0].date.slice(0, 7) === cells[13].date.slice(0, 7)
  const weeks = Array.from({ length: 12 }, (_, i) => {
    const week = cells.slice(i * 7, i * 7 + 7)
    const firstOfMonth = week.find(day => day.date.endsWith('-01') && day.date <= through)
    const labelDate = firstOfMonth ?? (i === 0 && showFirstMonth ? week[0] : null)
    return { week, month: labelDate ? Number(labelDate.date.slice(5, 7)) + '月' : '' }
  })
  return { weeks, through, total: days.reduce((sum, day) => sum + day.submissions, 0) }
})
</script>

<template>
  <section class="card min-w-0 p-4" aria-label="文章提交活跃度">
    <div class="flex items-center justify-between">
      <h2 class="text-sm font-semibold">文章提交活跃度</h2>
      <span class="text-xs text-muted">近 12 周</span>
    </div>
    <div class="mt-3 flex gap-2 text-[11px] text-muted">
      <div class="mt-5 grid grid-rows-7 gap-1 text-center leading-none" aria-hidden="true">
        <span v-for="(name, i) in weekdays" :key="i" class="self-center">{{ name }}</span>
      </div>
      <div class="grid min-w-0 flex-1 grid-cols-12 gap-1" @mouseleave="selected = ''">
        <div v-for="{ week, month } in calendar.weeks" :key="week[0].date" class="flex min-w-0 flex-col gap-1">
          <span class="h-4 whitespace-nowrap leading-4" aria-hidden="true">{{ month }}</span>
          <template v-for="cell in week" :key="cell.date">
            <button v-if="cell.date <= calendar.through" type="button" :aria-label="cell.label"
              :tabindex="cell.count || cell.date === calendar.through ? 0 : -1"
              class="aspect-square max-h-5 max-w-5 w-full rounded-[3px] hover:ring-1 hover:ring-link"
              :class="['heat-' + Math.min(cell.count, 4), { 'ring-1 ring-link': cell.date === calendar.through }]"
              @mouseenter="selected = cell.label" @focus="selected = cell.label"
              @click="selected = cell.label" @blur="selected = ''"></button>
          </template>
        </div>
      </div>
    </div>
    <p class="mt-3 text-[11px] text-muted tabular-nums" aria-live="polite">{{ selected || ('共 ' + calendar.total + ' 次提交') }}</p>
  </section>
</template>
