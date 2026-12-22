import { execFileSync } from 'node:child_process'

function checkLocalSocket(host) {
  if (!host.startsWith('unix:///') && !host.startsWith('npipe:////./pipe/')) {
    throw new Error('Для проверки нужен локальный сокет Docker')
  }
}

export function requireLocalDocker() {
  // DOCKER_CONTEXT can override DOCKER_HOST. Check both before starting Compose.
  if (process.env.DOCKER_HOST) checkLocalSocket(process.env.DOCKER_HOST)
  const endpoint = execFileSync('docker',
    ['context', 'inspect', '--format', '{{.Endpoints.docker.Host}}'], { encoding: 'utf8' })
  checkLocalSocket(endpoint.trim())
}
