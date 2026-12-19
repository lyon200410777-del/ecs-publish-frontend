<script setup lang="ts">
import { watch } from 'vue'
import type { Repo } from '../api'
import { useResource } from '../useResource'
import { admin, formatTime, type RepoInput } from './client'
import { useEditor } from './useEditor'
import PillPicker from './PillPicker.vue'

const { data, loading, load, error: loadError } = useResource(() => admin<Repo[]>('/repos'))
const { draft, editingId, busy, error, notice, edit, cancel, save, remove } = useEditor<RepoInput>(
  '/repos',
  () => ({
    name: '', displayWeight: 50, language: '', pillClass: 'pill-c1', visibility: 'private',
    publicUrl: '', role: '', description: '', architecture: '', enabled: true,
  }),
  load,
)

watch(() => draft.value?.visibility, visibility => {
  // 切回私库时立即移除旧外链，否则隐藏的输入框仍会带着地址提交。
  if (visibility === 'private' && draft.value) draft.value.publicUrl = ''
}, { flush: 'sync' })
</script>

<template>
  <form v-if="draft" class="card panel space-y-5" @submit.prevent="save(draft)">
    <div class="heading">
      <h1>{{ editingId ? '编辑仓库' : '新建仓库' }}</h1>
      <label class="check"><input v-model="draft.enabled" type="checkbox" />在前台展示</label>
    </div>
    <div class="grid gap-4 sm:grid-cols-[1fr_9rem]">
      <label class="field">仓库名称<input v-model.trim="draft.name" required maxlength="160" /></label>
      <label class="field">权重<input v-model.number="draft.displayWeight" type="number" required min="1" max="100" /></label>
    </div>
    <div class="grid gap-4 sm:grid-cols-3">
      <label class="field">可见性
        <select v-model="draft.visibility">
          <option value="private">私有 · Private</option>
          <option value="public">公开 · Public</option>
        </select>
      </label>
      <label class="field sm:col-span-2">公开链接
        <input v-model.trim="draft.publicUrl" type="url" maxlength="2048" :disabled="draft.visibility === 'private'"
          :placeholder="draft.visibility === 'private' ? '私有仓库不保留链接' : 'https://…'" />
      </label>
      <label class="field">技术栈<input v-model="draft.language" maxlength="100" /></label>
      <PillPicker v-model="draft.pillClass" />
      <label class="field">项目角色<input v-model="draft.role" maxlength="255" /></label>
      <label class="field sm:col-span-3">简介<textarea v-model="draft.description" maxlength="2000" rows="3" /></label>
      <label class="field sm:col-span-3">架构说明<textarea v-model="draft.architecture" maxlength="2000" rows="3" /></label>
    </div>
    <p v-if="error" class="failure" role="alert">保存失败，{{ error }}</p>
    <div class="edit-footer">
      <button type="button" class="secondary" :disabled="busy" @click="cancel">取消</button>
      <button class="primary-button" :disabled="busy">{{ busy ? '保存中…' : '保存仓库' }}</button>
    </div>
  </form>

  <template v-else>
    <div class="heading">
      <div class="tools"><h1>仓库管理</h1><span v-if="notice" role="status" class="pill pill-ok">{{ notice }}</span></div>
      <button class="primary-button" :disabled="busy" @click="edit()">新建仓库</button>
    </div>
    <p v-if="error" role="alert" class="failure">{{ error }}</p>
    <section class="card">
      <p v-if="loadError" class="row failure" role="alert">{{ loadError }} <button class="secondary" @click="load">重试</button></p>
      <p v-else-if="loading" role="status" class="empty">正在加载仓库…</p>
      <p v-else-if="!data?.length" class="empty">暂无仓库</p>
      <article v-for="item in data" v-else :key="item.id" class="row">
        <div class="min-w-0 flex-[1_1_20rem]">
          <div class="tools">
            <h2 class="row-title font-mono">{{ item.name }}</h2>
            <span class="pill" :class="item.visibility === 'private' ? 'pill-muted' : 'pill-ok'">{{ item.visibility === 'private' ? '私有' : '公开' }}</span>
            <span v-if="!item.enabled" class="pill pill-warn">已停用</span>
          </div>
          <div class="row-meta items-center">
            <span v-if="item.language" class="pill" :class="item.pillClass || 'pill-muted'">{{ item.language }}</span>
            <span v-if="item.role">{{ item.role }}</span><span>权重 {{ item.displayWeight }}</span>
            <time :datetime="item.updatedAt">{{ formatTime(item.updatedAt) }}</time>
          </div>
        </div>
        <div class="tools">
          <button class="secondary" :disabled="busy" @click="edit(item.id)">编辑</button>
          <button class="danger" :disabled="busy" @click="remove(item.id, item.name)">删除</button>
        </div>
      </article>
    </section>
  </template>
</template>
