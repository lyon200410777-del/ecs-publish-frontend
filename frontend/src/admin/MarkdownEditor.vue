<script setup lang="ts">
import { ref } from 'vue'
import MarkdownView from '../components/MarkdownView.vue'
import { isUpload } from '../utils/markdown'
import { errorText } from '../useResource'
import { admin } from './client'

defineProps<{ slug: string }>()
const content = defineModel<string>({ required: true })
const uploading = defineModel<boolean>('uploading', { required: true })
const editor = ref<HTMLTextAreaElement>()
const picker = ref<HTMLInputElement>()
const error = ref('')
const formats = new Map([
  ['image/png', 'png'], ['image/jpeg', 'jpg'], ['image/gif', 'gif'], ['image/webp', 'webp'],
])

function insertImage(file: File, url: string, beforeUpload: string) {
  const field = editor.value
  if (!field) return
  const alt = file.name.replace(/\.[^.]+$/, '').replace(/[\[\]\\\r\n]/g, '') || '图片'
  // 如果上传期间正文有改动，保留当前选中的新文字，在光标前插入图片。
  const end = field.value === beforeUpload ? field.selectionEnd : field.selectionStart
  field.setRangeText('![' + alt + '](' + url + ')', field.selectionStart, end, 'end')
  content.value = field.value
  field.focus()
}

async function upload(file?: File) {
  if (!file || uploading.value) return
  error.value = ''
  const extension = formats.get(file.type)
  if (!extension) {
    error.value = '请选择 PNG、JPEG、GIF 或 WebP 图片'
    return
  }
  if (file.size > 5 * 1024 * 1024) {
    error.value = '单张图片不能超过 5 MiB'
    return
  }
  const form = new FormData()
  const filename = /\.(?:png|jpe?g|gif|webp)$/i.test(file.name) ? file.name : 'image.' + extension
  form.append('file', file, filename)
  const beforeUpload = content.value
  uploading.value = true
  try {
    const { url } = await admin<{ url: string }>('/uploads', 'POST', form)
    if (!isUpload(url)) throw new Error('上传返回了无效的图片路径')
    insertImage(file, url, beforeUpload)
  } catch (err) {
    error.value = errorText(err)
  } finally {
    uploading.value = false
  }
}

function pick(event: Event) {
  const input = event.target as HTMLInputElement
  void upload(input.files?.[0])
  input.value = ''
}

function paste(event: ClipboardEvent) {
  const file = event.clipboardData?.files[0]
  if (!file) return
  event.preventDefault()
  void upload(file)
}

function exportMarkdown(slug: string) {
  const link = document.createElement('a')
  link.href = URL.createObjectURL(new Blob([content.value], { type: 'text/markdown;charset=utf-8' }))
  link.download = (slug || 'article') + '.md'
  link.click()
  window.setTimeout(() => URL.revokeObjectURL(link.href), 1000)
}
</script>

<template>
  <section class="min-w-0 space-y-3" @dragover.prevent @drop.prevent="upload($event.dataTransfer?.files[0])">
    <div class="heading">
      <label for="post-body" class="section-title">Markdown 正文</label>
      <div class="tools">
        <input ref="picker" type="file" hidden :accept="[...formats.keys()].join(',')" @change="pick" />
        <button type="button" class="secondary" :disabled="uploading" @click="picker?.click()">
          {{ uploading ? '正在上传…' : '上传图片' }}
        </button>
        <button type="button" class="secondary" @click="exportMarkdown(slug)">导出 .md</button>
      </div>
    </div>
    <p v-if="error" role="alert" class="failure">{{ error }}</p>
    <div class="grid min-w-0 gap-3 lg:grid-cols-2">
      <div class="min-w-0">
        <textarea id="post-body" ref="editor" v-model="content" required maxlength="4000000" spellcheck="false"
          class="code-input block h-[48vh] min-h-72" placeholder="在此输入 Markdown…" @paste="paste" />
        <p class="hint mt-2">可粘贴或拖入图片，单张不超过 5 MiB。</p>
      </div>
      <section class="sub-card h-[48vh] min-h-72 min-w-0 overflow-y-auto p-4" aria-label="实时预览">
        <h3 class="mb-4 text-xs font-semibold text-muted">实时预览</h3>
        <MarkdownView v-if="content" :source="content" />
        <p v-else class="hint">输入正文后可在这里查看效果。</p>
      </section>
    </div>
  </section>
</template>
