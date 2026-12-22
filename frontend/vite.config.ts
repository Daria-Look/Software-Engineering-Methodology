import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

const backend = {
  target: process.env.DIMS_API_URL || 'http://127.0.0.1:8080',
  changeOrigin: true,
}
const proxy = { '/api': backend, '/actuator/health': backend }

export default defineConfig({
  plugins: [react()],
  server: { host: '127.0.0.1', proxy },
  preview: { host: '127.0.0.1', proxy },
  test: { include: ['src/**/*.test.ts'] },
})
