import assert from 'node:assert/strict'
import { dirname, relative, resolve } from 'node:path'
import { after, before } from 'node:test'
import { SourceMapConsumer } from 'source-map-js'
import { build } from 'vite'
import { browser, profileWith, site } from './browser.mjs'
import './casebook.test.mjs'
import './interface.mjs'
import './workflow.mjs'
import './materials.mjs'
import './permissions.mjs'
import './revisions.mjs'
import './mobile.mjs'

const chunks = new Map()

before(async () => {
  assert.equal(browser, 'chrome')
  const bundle = await build({ logLevel: 'error', build: { write: false, sourcemap: 'hidden' } })
  for (const asset of bundle.output) {
    if (asset.type !== 'chunk') continue
    const url = new URL(asset.fileName, site).href
    const served = await fetch(url, { redirect: 'error', signal: AbortSignal.timeout(30000) })
    assert.equal(served.status, 200, url)
    assert.ok(await served.text() === asset.code, 'Запустите сервер с той же сборкой клиента')
    const lines = [0]
    for (const match of asset.code.matchAll(/\n/g)) lines.push(match.index + 1)
    chunks.set(url, {
      map: new SourceMapConsumer(asset.map), root: resolve('dist', dirname(asset.fileName)), lines,
      hit: new Uint8Array(asset.code.length),
    })
  }
  assert.ok(chunks.size)
})

profileWith({
  async start(driver) {
    await driver.sendDevToolsCommand('Profiler.enable')
    await driver.sendDevToolsCommand('Profiler.startPreciseCoverage', { detailed: true, callCount: false })
  },
  async record(driver) {
    const { result } = await driver.sendAndGetDevToolsCommand('Profiler.takePreciseCoverage')
    await driver.sendDevToolsCommand('Profiler.stopPreciseCoverage')
    for (const script of result) {
      const chunk = chunks.get(script.url)
      if (!chunk) continue
      // Nested ranges override their enclosing function in this script instance.
      const current = new Uint8Array(chunk.hit.length)
      const ranges = script.functions.flatMap(fn => fn.ranges)
      ranges.sort((a, b) => a.startOffset - b.startOffset || b.endOffset - a.endOffset)
      for (const { count, startOffset, endOffset } of ranges) current.fill(count > 0, startOffset, endOffset)
      for (let i = 0; i < current.length; i++) chunk.hit[i] |= current[i]
    }
  },
})

after(() => {
  const sources = new Map()
  for (const { map, root, hit, lines } of chunks.values()) {
    map.eachMapping(({ source, originalLine, generatedLine, generatedColumn }) => {
      if (!source || !originalLine) return
      const path = relative('src', resolve(root, source))
      if (path.startsWith('..') || !/\.tsx?$/.test(path)) return
      if (!sources.has(path)) sources.set(path, new Map())
      const counts = sources.get(path)
      const offset = lines[generatedLine - 1] + generatedColumn
      counts.set(originalLine, counts.get(originalLine) || Boolean(hit[offset]))
    })
  }
  let covered = 0
  let total = 0
  for (const [file, counts] of [...sources].sort()) {
    const n = [...counts.values()].filter(Boolean).length
    console.log(file, n + '/' + counts.size)
    total += counts.size
    covered += n
  }
  assert.ok(covered > 0, 'Нет измерений по исходному коду клиента')
  console.log('Строки клиента', covered + '/' + total, (100 * covered / total).toFixed(2) + '%')
})
