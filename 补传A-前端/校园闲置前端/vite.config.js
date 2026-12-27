import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

const backend = { target: 'http://127.0.0.1:8080', changeOrigin: false }

export default defineConfig({
  plugins: [vue()],
  // 允许通过 VS Code Live Server 直接打开 dist/index.html
  base: './',
  build: {
    rollupOptions: {
      output: {
        // 使用稳定文件名，避免 Live Server 缓存旧哈希文件导致白屏
        entryFileNames: 'assets/app.js',
        chunkFileNames: 'assets/[name].js',
        assetFileNames: ({ name }) => name?.endsWith('.css') ? 'assets/app.css' : 'assets/[name][extname]',
      },
    },
  },
  server: {
    port: 5173,
    host: '0.0.0.0',
    proxy: {
      '/api': backend,
      '/uploads': backend,
    },
  },
})
