import { onMounted, onUnmounted, ref, shallowRef } from 'vue'
import { fetchOverview, fetchProbe, type Overview, type Runtime } from './api'

export function useOverview() {
  const overview = shallowRef<Overview>()
  const runtime = shallowRef<Runtime>()
  const healthMs = ref<number>()
  const history = ref<number[]>([])
  const failed = ref(false)
  const probing = ref(false)
  const offline = ref(false)

  async function probe() {
    if (probing.value || !overview.value) return
    probing.value = true
    try {
      const result = await fetchProbe()
      healthMs.value = result.healthMs
      runtime.value = result.runtime
      history.value = [...history.value.slice(-29), result.healthMs]
      offline.value = false
    } catch {
      offline.value = true
      healthMs.value = undefined
      runtime.value = undefined
    } finally {
      probing.value = false
    }
  }

  async function load() {
    failed.value = false
    try {
      // 首个样本取自本次概览请求，不用随机数填充还没发生的探测。
      const start = performance.now()
      overview.value = await fetchOverview()
      history.value = [performance.now() - start]
      runtime.value = overview.value.runtime
      void probe()
    } catch {
      failed.value = true
    }
  }

  let timer: number
  onMounted(() => {
    void load()
    timer = window.setInterval(() => {
      if (!document.hidden) void probe()
    }, 15_000)
  })
  onUnmounted(() => window.clearInterval(timer))

  return { overview, runtime, healthMs, history, failed, probing, offline, probe, load }
}
