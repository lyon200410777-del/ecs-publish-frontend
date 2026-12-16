import { createApp } from 'vue'
import App from './App.vue'
import './style.css'

try {
  if (localStorage.getItem('theme') === 'light') document.documentElement.dataset.theme = 'light'
} catch {
  // 禁用本地存储时，仍然可以在本页切换主题。
}

createApp(App).mount('#app')
