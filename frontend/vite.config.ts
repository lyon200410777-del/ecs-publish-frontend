import tailwindcss from '@tailwindcss/vite'
import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vite'

// 保留浏览器请求的 Host，后端才能以相同的源校验后台写请求。
const backend = { target: 'http://127.0.0.1:8080', changeOrigin: false }

export default defineConfig({
  base: '/',
  plugins: [vue(), tailwindcss()],
  resolve: { preserveSymlinks: true },
  server: {
    proxy: {
      '/api': backend,
      '/healthz': backend,
      '/build-info.json': backend,
      '/uploads': backend,
    },
  },
  build: { outDir: 'dist', assetsDir: 'assets', emptyOutDir: true, assetsInlineLimit: 0 },
})
