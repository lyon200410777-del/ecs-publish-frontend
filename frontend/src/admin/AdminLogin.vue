<script setup lang="ts">
import { ref } from 'vue'
import UiIcon from '../components/UiIcon.vue'
import { login, loginNotice } from './client'
import { useAction } from './useAction'

const username = ref('')
const password = ref('')
const { busy, error, run } = useAction()

function submit() {
  void run(() => login(username.value, password.value))
}
</script>

<template>
  <div class="grid min-h-[65vh] place-items-center">
    <form class="card w-full max-w-sm overflow-hidden" @submit.prevent="submit">
      <div class="profile-cover flex h-24 items-center gap-3 px-6">
        <span class="monogram grid size-10 place-items-center rounded-xl"><UiIcon name="lock" class="size-5" /></span>
        <div>
          <p class="font-mono text-xs text-code">Lyon's Blog</p>
          <h1 class="text-xl font-bold">管理员登录</h1>
        </div>
      </div>
      <div class="space-y-5 p-6">
        <p v-if="loginNotice" role="status" class="text-sm text-code">{{ loginNotice }}</p>
        <label class="field">用户名
          <input v-model.trim="username" required autocomplete="username" maxlength="64" />
        </label>
        <label class="field">密码
          <input v-model="password" required type="password" autocomplete="current-password" maxlength="72" />
        </label>
        <p v-if="error" role="alert" class="failure">{{ error === 'Invalid credentials' ? '用户名或密码错误' : error }}</p>
        <button class="primary-button w-full" :disabled="busy">{{ busy ? '登录中…' : '登录' }}</button>
      </div>
    </form>
  </div>
</template>
