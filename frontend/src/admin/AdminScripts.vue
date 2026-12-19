<script setup lang="ts">
import type { ScriptCard } from '../api'
import { useResource } from '../useResource'
import { admin, formatTime, type ScriptInput } from './client'
import { useEditor } from './useEditor'

const { data, loading, load, error: loadError } = useResource(() => admin<ScriptCard[]>('/scripts'))
const { draft, editingId, busy, error, notice, edit, cancel, save, remove } = useEditor<ScriptInput>(
  '/scripts',
  () => ({ slug: '', displayWeight: 50, tagline: '', flow: '', sourcePath: '', content: '', enabled: true }),
  load,
)
</script>

<template>
  <form v-if="draft" class="card panel space-y-5" @submit.prevent="save(draft)">
    <div class="heading">
      <h1>{{ editingId ? '编辑脚本' : '新建脚本' }}</h1>
      <label class="check"><input v-model="draft.enabled" type="checkbox" />在脚本库展示</label>
    </div>
    <div class="grid gap-4 sm:grid-cols-[1fr_9rem]">
      <label class="field">脚本标识
        <input v-model.trim="draft.slug" required maxlength="160" pattern="[A-Za-z0-9][A-Za-z0-9_\-]*"
          placeholder="01_host_resource" title="以字母或数字开头，仅限字母、数字、下划线和短横线" />
      </label>
      <label class="field">权重
        <input v-model.number="draft.displayWeight" type="number" min="1" max="100" required />
      </label>
    </div>
    <div class="grid gap-4 sm:grid-cols-2">
      <label class="field">简介<input v-model="draft.tagline" maxlength="255" /></label>
      <label class="field">源码路径<input v-model.trim="draft.sourcePath" maxlength="512" placeholder="checks/01_host_resource.sh" /></label>
      <label class="field sm:col-span-2">执行流程<input v-model="draft.flow" maxlength="1000" /></label>
    </div>
    <label class="field">脚本源码
      <textarea v-model="draft.content" required class="code-input min-h-72" spellcheck="false" wrap="off"
        maxlength="4000000" placeholder="#!/usr/bin/env bash" />
    </label>
    <p class="hint">保存前请将密钥、令牌、真实邮箱和公网 IP 替换为占位符。</p>
    <p v-if="error" class="failure" role="alert">保存失败，{{ error }}</p>
    <div class="edit-footer">
      <button type="button" class="secondary" :disabled="busy" @click="cancel">取消</button>
      <button class="primary-button" :disabled="busy">{{ busy ? '保存中…' : '保存脚本' }}</button>
    </div>
  </form>

  <template v-else>
    <div class="heading">
      <div class="tools"><h1>脚本管理</h1><span v-if="notice" class="pill pill-ok" role="status">{{ notice }}</span></div>
      <button class="primary-button" :disabled="busy" @click="edit()">新建脚本</button>
    </div>
    <p v-if="error" class="failure" role="alert">{{ error }}</p>
    <section class="card">
      <p v-if="loadError" class="row failure" role="alert">{{ loadError }} <button class="secondary" @click="load">重试</button></p>
      <p v-else-if="loading" role="status" class="empty">正在加载脚本…</p>
      <p v-else-if="!data?.length" class="empty">暂无脚本</p>
      <article v-for="item in data" v-else :key="item.id" class="row">
        <div class="min-w-0 flex-[1_1_20rem]">
          <div class="tools">
            <h2 class="row-title font-mono">{{ item.slug }}</h2>
            <span class="pill" :class="item.enabled ? 'pill-ok' : 'pill-muted'">{{ item.enabled ? '已启用' : '已停用' }}</span>
          </div>
          <p v-if="item.tagline" class="hint mt-1">{{ item.tagline }}</p>
          <div class="row-meta">
            <span>权重 {{ item.displayWeight }}</span><span>{{ item.lineCount }} 行</span>
            <code :title="item.sha256">{{ item.sha256.slice(0, 12) }}</code>
            <time :datetime="item.updatedAt">{{ formatTime(item.updatedAt) }}</time>
          </div>
        </div>
        <div class="tools">
          <button class="secondary" :disabled="busy" @click="edit(item.id)">编辑</button>
          <button class="danger" :disabled="busy" @click="remove(item.id, item.slug)">删除</button>
        </div>
      </article>
    </section>
  </template>
</template>
