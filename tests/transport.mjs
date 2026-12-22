import assert from 'node:assert/strict'
import { get } from 'node:https'
import { test } from 'node:test'

const site = new URL(process.env.DIMS_SITE_URL || 'https://localhost:8443/')
assert.equal(site.protocol, 'https:')
assert.ok(['localhost', '127.0.0.1', '[::1]'].includes(site.hostname), 'Нужен локальный HTTPS-сервер')

function read(path) {
  const url = new URL(path, site)
  assert.equal(url.origin, site.origin)
  return new Promise((resolve, reject) => {
    const request = get(url, { timeout: 60000, rejectUnauthorized: true }, response => {
      const { authorized, authorizationError } = response.socket
      const protocol = response.socket.getProtocol()
      let body = ''
      response.setEncoding('utf8')
      response.on('data', chunk => { body += chunk })
      response.on('error', reject)
      response.on('end', () => resolve({
        protocol, authorized, authorizationError, status: response.statusCode, headers: response.headers, body,
      }))
    })
    request.on('timeout', () => request.destroy(new Error('Сервер не ответил за 60 секунд')))
    request.on('error', reject)
  })
}

test('сертификат, TLS 1.3, заголовки и ресурсы одной сборки', async () => {
  const page = await read('/')
  assert.equal(page.authorized, true, page.authorizationError)
  assert.equal(page.protocol, 'TLSv1.3')
  assert.equal(page.status, 200)
  assert.match(page.headers['strict-transport-security'], /max-age=[1-9]/)
  assert.match(page.headers['content-security-policy'], /script-src 'self';/)
  assert.equal(page.headers['x-content-type-options'], 'nosniff')
  const assets = [...page.body.matchAll(/(?:src|href)="([^"]+\.(?:js|css|svg))"/g)].map(match => match[1])
  for (const extension of ['js', 'css', 'svg']) assert.ok(assets.some(path => path.endsWith('.' + extension)))
  for (const path of assets) {
    const asset = await read(path)
    assert.equal(asset.status, 200, path)
    assert.match(asset.headers['content-type'], /javascript|css|svg/)
    assert.ok(asset.body.length, path)
  }
})

test('публичное состояние сервиса не раскрывает данные о делах и метриках', async () => {
  const health = await read('/actuator/health')
  assert.equal(health.status, 200)
  assert.deepEqual(JSON.parse(health.body), { status: 'UP' })
  for (const path of ['/actuator/metrics', '/api/cases', '/api/admin/audit']) {
    assert.equal((await read(path)).status, 401, path)
  }
})
