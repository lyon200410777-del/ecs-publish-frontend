<script setup lang="ts">
import { computed, ref } from 'vue'
import type { ScriptCard } from '../api'
import CoverArt from '../components/CoverArt.vue'
import { useResource } from '../useResource'
import { admin, type PostInput } from './client'
import MarkdownEditor from './MarkdownEditor.vue'
import PillPicker from './PillPicker.vue'

defineProps<{ editing: boolean; busy: boolean; error: string }>()
const post = defineModel<PostInput>({ required: true })
const emit = defineEmits<{ cancel: []; save: [input: PostInput] }>()
const uploading = ref(false)
const { data: scripts, load, error: scriptError } = useResource(() => admin<ScriptCard[]>('/scripts'))
const covers = { cicd: 'CI/CD', pam: 'SSH / PAM', check: '监控巡检', sqlite: '数据库' }
const actions = computed(() => {
  const draft = { value: 'DRAFT', label: '保存草稿', className: 'secondary' }
  const publish = { value: 'PUBLISHED', label: '发布文章', className: 'primary-button' }
  // 回车会触发首个提交按钮，已发布文章默认保持发布状态。
  if (post.value.status === 'PUBLISHED') {
    return [{ ...publish, label: '更新文章' }, { ...draft, label: '下线并转为草稿' }]
  }
  return [draft, publish]
})

function submit(event: SubmitEvent) {
  if (uploading.value) return
  const button = event.submitter as HTMLButtonElement | null
  const status = button?.value ?? post.value.status
  if (status !== 'DRAFT' && status !== 'PUBLISHED') return
  emit('save', { ...post.value, status })
}
</script>

<template>
  <form class="card panel space-y-5" @submit.prevent="submit">
    <div class="heading">
      <div class="tools">
        <h1>{{ editing ? '编辑文章' : '新建文章' }}</h1>
        <span v-if="post.status === 'PUBLISHED'" class="pill pill-ok">已发布</span>
        <span v-else class="pill pill-muted">草稿</span>
      </div>
      <button type="button" class="secondary" :disabled="busy || uploading" @click="$emit('cancel')">返回列表</button>
    </div>
    <div class="grid gap-4 md:grid-cols-[2fr_1fr_7rem]">
      <label class="field">标题<input v-model.trim="post.title" required maxlength="255" /></label>
      <label class="field">文章标识
        <input v-model.trim="post.slug" required maxlength="160" pattern="[A-Za-z0-9][A-Za-z0-9_\-]*"
          placeholder="ecs-guide" title="以字母或数字开头，仅限字母、数字、下划线和短横线" />
      </label>
      <label class="field">权重
        <input v-model.number="post.displayWeight" type="number" min="1" max="100" required title="90 及以上置顶" />
      </label>
    </div>
    <label class="field">摘要<textarea v-model="post.excerpt" rows="2" maxlength="1000" /></label>
    <MarkdownEditor v-model="post.contentMd" v-model:uploading="uploading" :slug="post.slug" />
    <div class="grid items-end gap-4 sm:grid-cols-2 lg:grid-cols-[8rem_1fr_1fr_1.5fr_auto]">
      <CoverArt class="h-20 rounded-xl" :cover-key="post.coverKey" />
      <label class="field">文章封面
        <select v-model="post.coverKey">
          <option v-if="!Object.hasOwn(covers, post.coverKey)" :value="post.coverKey">默认封面</option>
          <option v-for="(label, key) in covers" :key="key" :value="key">{{ label }}</option>
        </select>
      </label>
      <PillPicker v-model="post.pillClass" />
      <label class="field">关联脚本
        <select v-model="post.scriptSlug">
          <option value="">不关联</option>
          <option v-if="post.scriptSlug && !scripts?.some(item => item.slug === post.scriptSlug)" :value="post.scriptSlug">
            {{ post.scriptSlug }}（不可用）
          </option>
          <option v-for="item in scripts" :key="item.id" :value="item.slug" :disabled="!item.enabled">
            {{ item.slug }}{{ item.enabled ? '' : '（已停用）' }}
          </option>
        </select>
      </label>
      <label class="check min-h-10"><input v-model="post.includeTopology" type="checkbox" />附部署拓扑图</label>
    </div>
    <p v-if="scriptError" role="alert" class="failure">无法加载脚本列表 <button type="button" class="text-link" @click="load">重试</button></p>
    <p v-if="error" role="alert" class="failure">保存失败，{{ error }}</p>
    <div class="edit-footer">
      <span class="hint mr-auto">权重达到 90 时，文章会在首页置顶。</span>
      <button v-for="action in actions" :key="action.value" type="submit" :value="action.value"
        :class="action.className" :disabled="busy || uploading">{{ action.label }}</button>
    </div>
  </form>
</template>
