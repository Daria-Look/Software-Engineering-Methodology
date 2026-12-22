import assert from 'node:assert/strict'
import { mkdtemp } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { login, prepare, request, run, sql, stages } from './runner.mjs'

const mode = process.argv[2]
if (!['check', 'volume', 'load', 'stress'].includes(mode)) throw new Error('Режимы — check, volume, load, stress')
const folder = await mkdtemp(join(process.env.DIMS_RESULTS || tmpdir(), 'casebook-' + mode + '-'))
console.log(folder)

async function simultaneousEdits() {
  const path = '/api/cases/1000000001/evidence/1200000001'
  const sessions = await Promise.all([login('measure1'), login('measure1')])
  const originals = await Promise.all(sessions.map(token => request(path, token)))
  assert.deepEqual(originals[0], originals[1])
  const { title, type, importance, foundAt, location, version } = originals[0]
  const edits = await Promise.all(sessions.map((token, index) => request(path, token, {
    title, type, importance, foundAt, location, version, description: 'Дополнение ' + version + '-' + index,
  }, 'PUT', [200, 409])))
  const saved = await request(path, sessions[0])
  assert.equal(edits.filter(item => item.code === 'STALE').length, 1)
  assert.equal(saved.version, version + 1)
  assert.equal(saved.description, edits.find(item => item.id).description)
  console.log('Concurrent PUT: one success, one STALE, version', saved.version)
}

async function verifyRecovery(runId, count) {
  const token = await login('measure1')
  const path = '/api/cases/1000000001'
  assert.equal((await request(path, token)).summary.id, 1000000001)
  const saved = await request(path + '/evidence', token, {
    title: 'Проверка после нагрузки', type: 'DOCUMENT', description: 'Багажная квитанция', importance: 'LOW',
    foundAt: '2026-03-01T10:00:00Z', location: 'Вокзал',
  })
  assert.equal((await request(path + '/evidence/' + saved.id, token)).title, saved.title)
  assert.equal(Number(sql("select count(*) from evidence where title = 'Опись " + runId + "'")), count)
  console.log('Recovery: open case, add and read evidence, recheck all registrations')
}

function timing(results, label) {
  const values = results.filter(r => r.label === label).map(r => Number(r.elapsed)).sort((a, b) => a - b)
  if (!values.length) return { n: 0 }
  const average = Math.round(values.reduce((sum, n) => sum + n, 0) / values.length)
  return { n: values.length, avg: average, p95: values[Math.ceil(values.length * 0.95) - 1], max: values.at(-1) }
}

async function searchMaterials(cases) {
  const token = await login('measure1')
  const total = Number(sql("select count(*) from evidence where title like 'Бирка %'"))
  assert.ok(total >= cases * 9)
  const timings = []
  for (let page = 0; page < 10; page++) {
    const start = performance.now()
    const hits = await request('/api/cases/search?q=' + encodeURIComponent('Бирка') + '&page=' + page, token)
    timings.push({ label: 'materials', elapsed: Math.ceil(performance.now() - start) })
    assert.equal(hits.total, total)
    assert.equal(hits.page, page)
    assert.equal(hits.items.length, 20)
    assert.ok(hits.items.every(item => item.kind === 'EVIDENCE' && item.label.startsWith('Бирка ')))
  }
  const materials = timing(timings, 'materials')
  console.log(JSON.stringify({ cases, matches: total, materials }))
  assert.ok(materials.max <= 7000, 'Сквозной поиск занял больше 7 с')
}

function summarize(results, samples, seconds) {
  const peak = key => Math.max(...samples.map(s => Number(s[key]) || 0))
  const times = Object.fromEntries(['login', 'open', 'search', 'register'].map(label => [label, timing(results, label)]))
  const report = {
    requests: results.length, seconds, rps: +(results.length / seconds).toFixed(2),
    users: Math.max(...results.map(r => +r.allThreads)), errors: results.filter(r => r.success !== 'true').length,
    serverErrors: results.filter(r => /^5\d\d$/.test(r.responseCode)).length,
    peakCpuPercent: +(100 * peak('process.cpu.usage')).toFixed(2),
    peakMemoryMiB: Math.round(peak('jvm.memory.used') / 1048576),
    peakActiveConnections: peak('hikaricp.connections.active'), poolSize: peak('hikaricp.connections.max'),
    metricsErrors: samples.filter(s => s.error).length, ...times,
  }
  console.log(JSON.stringify(report))
  return report
}

for (const cases of mode === 'volume' ? [100, 1000, 10000] : [100]) {
  const workers = mode === 'stress' ? 150 : mode === 'load' ? 50 : 1
  const admin = await prepare(cases, workers)
  const runId = mode + '-' + Date.now()
  const { results, samples } = await run(mode, admin, folder, runId)
  assert.ok(results.length > 0, 'Нет измерений JMeter')
  const start = Math.min(...results.map(r => +r.timeStamp))
  const end = Math.max(...results.map(r => +r.timeStamp + +r.elapsed))
  const totals = summarize(results, samples, (end - start) / 1000)
  const schedule = stages[mode]
  for (const [i, [offset, users]] of schedule.entries()) {
    const from = start + offset * 1000
    const to = schedule[i + 1] ? start + schedule[i + 1][0] * 1000 : end + 1
    const inStage = t => t >= from && t < to
    const rows = results.filter(r => inStage(+r.timeStamp))
    assert.ok(rows.length, 'Нет запросов на ступени ' + offset)
    const stable = rows.filter(r => +r.timeStamp >= from + 10000 && +r.timeStamp < to - 10000)
    assert.ok(stable.length && stable.every(r => +r.allThreads === users), 'Не удержана нагрузка ' + users)
    const active = rows.filter(r => +r.allThreads === users)
    const times = active.map(r => +r.timeStamp + +r.elapsed)
    const first = Math.min(...times)
    const last = Math.max(...times)
    const held = (last - first) / 1000
    console.log('Stage', offset, 'target', users, 'seconds at target', held)
    if (mode === 'stress' || users === 50) assert.ok(held >= (mode === 'stress' ? 300 : 600))
    const stage = summarize(active, samples.filter(s => s.time >= first && s.time <= last), held)
    assert.ok(stage.poolSize > 0, 'Нет данных Actuator на ступени ' + offset)
    assert.ok(stage.open.p95 <= 10000 && stage.search.max <= 7000 && stage.register.max <= 5000,
      'Время отклика выше норматива SRS на ступени ' + offset)
  }
  if (mode === 'load') assert.ok(totals.seconds >= 840)
  if (mode === 'stress') assert.ok(totals.seconds >= 1800)

  assert.equal((await request('/actuator/health')).status, 'UP')
  const successes = results.filter(r => r.label === 'register' && r.success === 'true').length
  const count = Number(sql("select count(*) from evidence where title = 'Опись " + runId + "'"))
  console.log('Successful POST', successes, 'database rows', count)
  assert.equal(count, successes)
  assert.equal(Number(sql('select count(*) from evidence')), cases * 10 + successes)
  assert.equal(Number(sql('select count(*) from cases')), cases)
  if (mode === 'load' || mode === 'check') await simultaneousEdits()
  if (mode === 'stress') await verifyRecovery(runId, count)
  if (mode === 'volume') {
    for (const label of ['open', 'search', 'register']) assert.equal(totals[label].n, 10)
    await searchMaterials(cases)
  }
  assert.equal(totals.errors, 0)
  assert.equal(totals.metricsErrors, 0)
  assert.equal(totals.users, workers)
  assert.ok(totals.open.p95 <= 10000 && totals.search.max <= 7000 && totals.register.max <= 5000,
    'Время отклика выше норматива SRS')
}
