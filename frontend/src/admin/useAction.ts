import { ref } from 'vue'
import { errorText } from '../useResource'

export function useAction() {
  const busy = ref(false)
  const error = ref('')

  async function run(action: () => Promise<void>) {
    if (busy.value) return
    busy.value = true
    error.value = ''
    try {
      await action()
    } catch (err) {
      error.value = errorText(err)
    } finally {
      busy.value = false
    }
  }

  return { busy, error, run }
}
