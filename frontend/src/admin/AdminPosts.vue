<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { PostCard } from '../api'
import { useResource } from '../useResource'
import PostEditor from './PostEditor.vue'
import { admin, formatTime, type PostInput } from './client'
import { useEditor } from './useEditor'

const status = ref<PostCard['status'] | ''>('')
const search = ref('')
const { data: posts, error: listError, loading, load } = useResource(() => {
  const query = status.value ? '?status=' + status.value : ''
  return admin<PostCard[]>('/posts' + query)
})
const { draft, editingId, busy, error, notice, edit, cancel, save, remove } = useEditor<PostInput>('/posts', () => ({
  title: '', slug: '', excerpt: '', contentMd: '', coverKey: 'cicd', pillClass: 'pill-c1',
  status: 'DRAFT', displayWeight: 50, includeTopology: false, scriptSlug: '', publishedAt: null,
}), load)

const filtered = computed(() => {
  const query = search.value.trim().toLocaleLowerCase()
  return (posts.value ?? []).filter(post =>
    [post.title, post.slug, post.excerpt].some(text => text.toLocaleLowerCase().includes(query)),
  )
})
watch(status, load)
</script>

<template>
  <PostEditor v-if="draft" v-model="draft" :editing="editingId !== undefined" :error="error" :busy="busy"
    @cancel="cancel" @save="save" />

  <div v-else class="space-y-4">
    <div class="heading">
      <div class="tools"><h1>文章管理</h1><span v-if="notice" role="status" class="pill pill-ok">{{ notice }}</span></div>
      <button class="primary-button" :disabled="busy" @click="edit()">新建文章</button>
    </div>
    <p v-if="error" role="alert" class="failure">{{ error }}</p>
    <div class="card panel grid gap-3 sm:grid-cols-[minmax(8rem,12rem)_minmax(12rem,1fr)]">
      <label class="field">状态
        <select v-model="status">
          <option value="">全部</option><option value="DRAFT">草稿</option><option value="PUBLISHED">已发布</option>
        </select>
      </label>
      <label class="field">搜索 <input v-model="search" type="search" placeholder="标题、标识或摘要" /></label>
    </div>
    <section class="card" aria-label="文章列表">
      <p v-if="listError" role="alert" class="panel failure">
        {{ listError }} <button type="button" class="secondary ml-2" @click="load">重试</button>
      </p>
      <p v-else-if="loading" role="status" class="empty">正在加载文章…</p>
      <p v-else-if="!filtered.length" class="empty">暂无符合条件的文章</p>
      <ul v-else>
        <li v-for="post in filtered" :key="post.id" class="row">
          <div class="min-w-0 flex-[1_1_20rem]">
            <div class="flex flex-wrap items-center gap-2">
              <h2 class="row-title">{{ post.title }}</h2>
              <span class="pill" :class="post.status === 'PUBLISHED' ? 'pill-ok' : 'pill-muted'">
                {{ post.status === 'PUBLISHED' ? '已发布' : '草稿' }}
              </span>
            </div>
            <div class="row-meta">
              <span class="font-mono">{{ post.slug }}</span><span>权重 {{ post.displayWeight }}</span>
              <span>{{ post.viewCount }} 次浏览</span><time :datetime="post.updatedAt">{{ formatTime(post.updatedAt) }}</time>
            </div>
          </div>
          <div class="tools">
            <button class="secondary" :disabled="busy" @click="edit(post.id)">编辑</button>
            <button class="danger" :disabled="busy" @click="remove(post.id, post.title)">删除</button>
          </div>
        </li>
      </ul>
    </section>
  </div>
</template>
