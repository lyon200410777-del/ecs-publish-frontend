<script setup lang="ts">
import { computed, onUnmounted, ref } from 'vue'
import TopNav from './components/TopNav.vue'
import OrbitalHub from './components/OrbitalHub.vue'
import ArticleActivity from './components/ArticleActivity.vue'
import SpaceStation from './components/SpaceStation.vue'
import ModuleBanner from './components/ModuleBanner.vue'
import PostsModule from './modules/PostsModule.vue'
import ScriptsModule from './modules/ScriptsModule.vue'
import CicdModule from './modules/CicdModule.vue'
import ReposModule from './modules/ReposModule.vue'
import { currentRoute, serverNodes } from './navigation'
import type { Post } from './api'
import { useOverview } from './useOverview'

const { overview, failed, load } = useOverview()
const route = ref(currentRoute())
const active = computed(() => route.value.page.id)
const reading = computed(() => active.value === 'posts' && Boolean(route.value.slug))
const counts = computed(() => ({
  posts: overview.value?.posts.length ?? 0,
  scripts: overview.value?.scripts.length ?? 0,
  repos: overview.value?.repos.length ?? 0,
}))
const mainEl = ref<HTMLElement>()
const pickedScript = ref('')
const activeScript = computed(() => {
  const list = overview.value?.scripts ?? []
  return list.some(item => item.slug === pickedScript.value) ? pickedScript.value : (list[0]?.slug ?? '')
})

function selectScript(slug: string) {
  if (overview.value?.scripts.some(item => item.slug === slug)) pickedScript.value = slug
}

function selectRepo(name: string) {
  const el = document.getElementById('repo-' + name)
  if (!el) return
  const behavior = matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth'
  el.scrollIntoView({ behavior, block: 'start' })
}

function recordVisit(post: Post) {
  const current = overview.value
  if (!current) return
  const posts = current.posts.map(card => card.id === post.id ? { ...card, viewCount: post.viewCount } : card)
  overview.value = { ...current, posts }
}

// 宽屏时轨道导航和正文并排，回到顶部即可；窄屏时直接滚到正文区。
function updateRoute() {
  route.value = currentRoute()
  const behavior = matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth'
  if (mainEl.value && !matchMedia('(min-width: 80rem)').matches) mainEl.value.scrollIntoView({ behavior, block: 'start' })
  else window.scrollTo({ top: 0, behavior })
}
window.addEventListener('hashchange', updateRoute)
onUnmounted(() => window.removeEventListener('hashchange', updateRoute))
</script>

<template>
  <div class="showcase flex min-h-screen flex-col" :data-module="active">
    <TopNav :active="active" />

    <div class="w-full flex-1 pb-14">
      <section v-if="failed" class="mx-auto mt-8 max-w-2xl px-4 sm:px-6" role="alert">
        <div class="card flex flex-wrap items-center justify-between gap-4 p-6">
          <div>
            <h1 class="font-semibold">暂时无法加载博客</h1>
            <p class="mt-1 text-sm text-muted">服务暂时不可用，请稍后重试。</p>
          </div>
          <button class="primary-button" @click="load">重试</button>
        </div>
      </section>

      <div v-else-if="!overview" role="status" class="hero-grid">
        <span class="sr-only">正在加载博客</span>
        <div class="hero-hub px-4 pt-5 sm:px-6 xl:p-0">
          <div class="card skeleton h-44 xl:size-[256px] xl:rounded-none xl:rounded-br-full"></div>
        </div>
        <div class="hero-banner px-4 sm:px-6 xl:px-0 xl:pt-10">
          <div class="card skeleton h-[240px]"></div>
        </div>
        <div class="hero-side hidden xl:block xl:pt-12">
          <div class="card skeleton h-[220px]"></div>
        </div>
        <div class="hero-main mx-auto w-full max-w-[1440px] px-4 sm:px-6 xl:px-10">
          <div class="card skeleton h-72"></div>
        </div>
      </div>

      <div v-else class="hero-grid" :class="{ 'is-reading': reading }">
        <div class="hero-hub px-4 pt-5 sm:px-6 xl:p-0">
          <OrbitalHub :active="active" :counts="counts" />
        </div>

        <div v-if="!reading" class="hero-banner min-w-0 px-4 sm:px-6 xl:px-0 xl:py-6">
          <ModuleBanner :active="active" :version="overview.build.version" :counts="counts"
            :active-script="activeScript" @select-script="selectScript" @select-repo="selectRepo" />
        </div>

        <aside v-if="!reading" class="hero-side hidden min-w-0 xl:block xl:pt-12">
          <ArticleActivity class="activity-bare" :activity="overview.postActivity" />
          <div class="aside-divider my-4" aria-hidden="true"></div>
          <ul class="flex items-center justify-between gap-3" aria-label="服务器节点">
            <li v-for="(st, i) in serverNodes" :key="st.name"
              class="station-item inline-flex cursor-default items-center gap-2" :class="'tone-' + st.tone" :title="st.title">
              <SpaceStation class="station-icon h-5 w-[38px] shrink-0 2xl:h-6 2xl:w-[44px]" :style="{ animationDelay: i * -2.4 + 's' }" />
              <div class="leading-tight">
                <div class="whitespace-nowrap font-mono text-[11px] font-semibold tracking-[0.01em]" style="color: var(--tone)">{{ st.name }}</div>
                <div class="mt-0.5 whitespace-nowrap text-[10px] text-muted">{{ st.meta }}</div>
              </div>
            </li>
          </ul>
        </aside>

        <div v-if="!reading" class="hero-rule mx-auto w-full max-w-[1440px] px-4 sm:px-6 xl:px-10" aria-hidden="true">
          <div class="aside-divider"></div>
        </div>

        <main ref="mainEl" class="hero-main mx-auto w-full min-w-0 scroll-mt-16 px-4 sm:px-6 xl:scroll-mt-6 xl:px-10"
          :class="reading ? 'max-w-[980px] xl:pt-10 xl:pr-12' : 'max-w-[1440px]'">
          <Transition name="stage-fade" mode="out-in">
            <PostsModule v-if="active === 'posts'" key="posts" :posts="overview.posts" :slug="route.slug"
              :version="overview.build.version" :activity="overview.postActivity" @visited="recordVisit" />
            <ScriptsModule v-else-if="active === 'scripts'" key="scripts" :scripts="overview.scripts"
              :selected="activeScript" @select="selectScript" />
            <CicdModule v-else-if="active === 'cicd'" key="cicd" :releases="overview.releases" />
            <ReposModule v-else key="repos" :repos="overview.repos" />
          </Transition>
        </main>
      </div>
    </div>

    <footer class="border-t border-line/60 py-5 text-xs text-muted">
      <div class="mx-auto flex max-w-[1440px] flex-wrap items-center justify-center gap-x-3 gap-y-1.5 px-4 sm:px-6 xl:px-8">
        <span>© 2026 Lyon</span>
        <span class="text-line" aria-hidden="true">·</span>
        <a href="https://beian.miit.gov.cn/" target="_blank" rel="noopener noreferrer"
          class="transition-colors hover:text-link">桂ICP备2026024671号-1</a>
      </div>
    </footer>
  </div>
</template>
