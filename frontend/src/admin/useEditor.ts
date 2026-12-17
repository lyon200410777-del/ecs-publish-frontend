import { ref, type Ref } from 'vue'
import { admin } from './client'
import { useAction } from './useAction'

export function useEditor<T extends object>(path: string, initial: () => T, refresh: () => Promise<void>) {
  const draft = ref<T>() as Ref<T | undefined>
  const editingId = ref<number>()
  const notice = ref('')
  const { busy, error, run } = useAction()

  function edit(id?: number) {
    notice.value = ''
    return run(async () => {
      const fields = initial()
      if (id !== undefined) {
        const detail = await admin<T>(path + '/' + id)
        // 以表单初值为写入字段清单，避免把浏览量、摘要等只读字段发回服务器。
        for (const key of Object.keys(fields) as (keyof T)[]) fields[key] = detail[key]
      }
      editingId.value = id
      draft.value = fields
      window.scrollTo(0, 0)
    })
  }

  function cancel() {
    draft.value = undefined
    error.value = ''
    window.scrollTo(0, 0)
  }

  function save(input: T) {
    return run(async () => {
      const id = editingId.value
      if (id === undefined) await admin(path, 'POST', input)
      else await admin(path + '/' + id, 'PUT', input)
      cancel()
      notice.value = '已保存'
      await refresh()
    })
  }

  function remove(id: number, name: string) {
    if (!window.confirm('确定删除「' + name + '」？删除后无法恢复。')) return
    notice.value = ''
    return run(async () => {
      await admin(path + '/' + id, 'DELETE')
      notice.value = '已删除'
      await refresh()
    })
  }

  return { draft, editingId, busy, error, notice, edit, cancel, save, remove }
}
