import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { execFileSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'

function cliZip() {
  const script = fileURLToPath(new URL('../cli/package_cli.py', import.meta.url))
  return execFileSync(process.platform === 'win32' ? 'python' : 'python3', ['-B', script])
}

const campApiTarget = process.env.CAMP_API_TARGET || 'http://127.0.0.1:8081'

// https://vite.dev/config/
export default defineConfig({
  plugins: [vue(), {
    name: 'wenshu-cli',
    configureServer(server) {
      server.middlewares.use('/wenshu-cli.zip', (_req, res) => {
        res.setHeader('Content-Type', 'application/zip')
        res.end(cliZip())
      })
    },
    generateBundle() {
      this.emitFile({ type:'asset', fileName:'wenshu-cli.zip', source:cliZip() })
    },
  }],
  server: {
    host: '0.0.0.0',
    allowedHosts: ['smartcourse.nat200.top', '.natapp.cc', '.nat200.top'],
    proxy: {
      // Keep the original Origin and Set-Cookie so the camp backend can bind
      // the browser session to this origin without an extra cookie domain.
      '/practical-training/api/integration': {
        target: campApiTarget,
        changeOrigin: false,
      },
      '/api': {
        target: process.env.COURSE_PROXY || 'http://127.0.0.1:8080',
        changeOrigin: true,
      },
      '/uploads': {
        target: process.env.COURSE_PROXY || 'http://127.0.0.1:8080',
        changeOrigin: true,
      },
      '/ws': {
        target: process.env.COURSE_PROXY || 'http://127.0.0.1:8080',
        changeOrigin: true,
        ws: true,
      },
    },
  },
})
