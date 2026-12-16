import tailwindcss from '@tailwindcss/vite'
import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vite'

const backend = 'http://127.0.0.1:8080'

export default defineConfig({
  base: '/',
  plugins: [vue(), tailwindcss()],
  resolve: { preserveSymlinks: true },
  server: {
    proxy: {
      '/api': backend,
      '/healthz': backend,
      '/build-info.json': backend,
    },
  },
  build: { outDir: 'dist', assetsDir: 'assets', emptyOutDir: true, assetsInlineLimit: 0 },
})
