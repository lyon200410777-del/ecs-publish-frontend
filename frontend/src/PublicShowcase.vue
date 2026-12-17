<script setup lang="ts">
import { computed, onUnmounted, ref } from 'vue'
import TopNav from './components/TopNav.vue'
import LeftSidebar from './components/LeftSidebar.vue'
import PostsModule from './modules/PostsModule.vue'
import ScriptsModule from './modules/ScriptsModule.vue'
import CicdModule from './modules/CicdModule.vue'
import ReposModule from './modules/ReposModule.vue'
import { currentRoute } from './navigation'
import type { Post } from './api'
import { useOverview } from './useOverview'

const { overview, runtime, healthMs, history, failed, probing, offline, probe, load } = useOverview()
const route = ref(currentRoute())
const active = computed(() => route.value.page.id)
const wide = computed(() => active.value === 'scripts' || active.value === 'cicd')

function recordVisit(post: Post) {
  const card = overview.value?.posts.find(item => item.id === post.id)
  if (card) card.viewCount = post.viewCount
}

function updateRoute() {
  route.value = currentRoute()
  window.scrollTo(0, 0)
}
window.addEventListener('hashchange', updateRoute)
onUnmounted(() => window.removeEventListener('hashchange', updateRoute))
</script>

<template>
  <div class="aurora-bg min-h-screen">
    <TopNav :active="active" :health-ms="healthMs" :offline="offline || failed"
      :busy="probing || (!overview && !failed)" @probe="failed ? load() : probe()" />

    <div class="max-w-6xl mx-auto px-4 sm:px-6 py-6 sm:py-8 grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
      <section v-if="failed" class="card lg:col-span-12 flex flex-wrap items-center justify-between gap-4 p-6" role="alert">
        <div>
          <h1 class="font-semibold">暂时无法加载博客</h1>
          <p class="mt-1 text-sm text-muted">服务暂时不可用，请稍后重试。</p>
        </div>
        <button class="primary-button" @click="load">重试</button>
      </section>

      <div v-else-if="!overview" role="status" class="lg:col-span-12 grid gap-6 lg:grid-cols-3">
        <span class="sr-only">正在加载博客</span>
        <div class="card skeleton hidden h-64 lg:block"></div>
        <div class="grid gap-4 sm:grid-cols-2 lg:col-span-2">
          <div class="card skeleton h-60 sm:col-span-2"></div>
          <div v-for="n in 2" :key="n" class="card skeleton h-72"></div>
        </div>
      </div>

      <template v-else>
        <main :class="wide ? 'lg:col-span-12 lg:order-1 min-w-0' : 'lg:col-span-8 lg:order-2 min-w-0'">
          <PostsModule v-if="active === 'posts'" :posts="overview.posts" :slug="route.slug" @visited="recordVisit" />
          <ScriptsModule v-else-if="active === 'scripts'" :scripts="overview.scripts" />
          <CicdModule v-else-if="active === 'cicd'" :build="overview.build" :releases="overview.releases" />
          <ReposModule v-else :repos="overview.repos" />
        </main>
        <aside :class="wide
          ? 'lg:col-span-12 lg:order-2 grid grid-cols-1 md:grid-cols-3 gap-4'
          : 'lg:col-span-4 lg:order-1 grid grid-cols-1 gap-4 lg:sticky lg:top-20'">
          <LeftSidebar :health-ms="healthMs" :runtime="runtime" :history="history"
            :offline="offline" :probing="probing" @probe="probe" />
        </aside>
      </template>
    </div>
  </div>
</template>
