import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  test: {
    environment: 'jsdom',
    globals: true,
    coverage: {
      provider: 'v8',
      reporter: ['text', 'html', 'json-summary'],
      include: [
        'src/api/**/*.ts',
        'src/stores/**/*.ts',
        'src/utils/**/*.ts',
        'src/router/**/*.ts',
      ],
    },
  },
})
