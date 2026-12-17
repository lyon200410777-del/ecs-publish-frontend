import { ref, shallowRef } from 'vue'

export function errorText(error: unknown) {
  return error instanceof Error ? error.message : '请求失败，请稍后重试'
}

export function useResource<T>(fetchData: () => Promise<T>) {
  const data = shallowRef<T>()
  const loading = ref(false)
  const error = ref('')
  let latest = 0

  async function load() {
    const request = ++latest
    loading.value = true
    error.value = ''
    try {
      const result = await fetchData()
      // 快速切换筛选条件时，较早发出的请求可能更晚返回。
      if (request === latest) data.value = result
    } catch (err) {
      if (request === latest) error.value = errorText(err)
    } finally {
      if (request === latest) loading.value = false
    }
  }

  void load()
  return { data, error, loading, load }
}
