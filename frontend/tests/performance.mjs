import assert from 'node:assert/strict'
import { createHash } from 'node:crypto'
import { test } from 'node:test'
import { all, browser, click, driver, login, logout, visible } from './browser.mjs'
import { api, attach, dismiss, fillCase, fillEvidence, fillTask, session, submit, team, textIn, type, viewport } from './scenario.mjs'

const limits = { initial: 3000, open: 10000, saveCase: 5000, saveEvidence: 5000, saveTask: 5000,
  search: 7000, graph: 15000, upload: 30000 }
const measurements = Object.fromEntries(Object.keys(limits).map(name => [name, []]))

async function initialLoad() {
  const ready = () => {
    const observer = new MutationObserver(() => {
      if (!document.querySelector('form [name=password]')?.offsetWidth) return
      observer.disconnect()
      requestAnimationFrame(() => requestAnimationFrame(() => { window.loginReady = Math.ceil(performance.now()) }))
    })
    observer.observe(document, { childList: true, subtree: true })
  }
  await driver.sendDevToolsCommand('Page.addScriptToEvaluateOnNewDocument', { source: '(' + ready + ')()' })
  for (let i = 0; i < 5; i++) {
    await driver.sendDevToolsCommand('Network.clearBrowserCache', {})
    await driver.navigate().refresh()
    const elapsed = await driver.wait(() => driver.executeScript('return window.loginReady'), 15000, 'Форма входа')
    if (elapsed > limits.initial) {
      console.log('initial', await driver.executeScript(
        'return performance.getEntriesByType("resource").map(r => [new URL(r.name).pathname, Math.ceil(r.duration)])'))
    }
    measurements.initial.push(elapsed)
  }
}

async function prepare(owner, agent, token) {
  async function create(title, size) {
    const file = await api('/cases', token, { title, description: 'Хищение имущества', priority: 'MEDIUM',
      openedAt: '2026-03-01', responsibleUserId: owner.id, memberIds: [agent.id] })
    const path = '/cases/' + file.summary.id
    const items = []
    for (let i = 1; i <= size; i++) {
      const row = await api(path + '/evidence', token, { title: 'Ведомость ' + i, description: 'Страница ' + i,
        type: 'DOCUMENT', location: 'Вокзал', foundAt: '2026-03-01T10:00:00Z', importance: 'MEDIUM' })
      items.push(row.id)
    }
    assert.equal((await api(path, token)).evidenceCount, size)
    if (size === 199) {
      const relationships = items.map(id => ({
        source: { type: 'CASE', id: file.summary.id }, target: { type: 'EVIDENCE', id },
        relationshipType: 'В материалах дела', confidence: 1, importance: 'MEDIUM',
      }))
      await api(path + '/graph', token, { expectedVersion: (await api(path + '/graph', token)).version, relationships })
      assert.equal((await api(path + '/graph', token)).nodes.length, 200)
    }
    return file.summary.id
  }
  return {
    registry: await create('Пропажа архива', 100),
    graph: await create('Проверка ведомостей', 199),
    work: await create('Осмотр вокзала', 0),
  }
}

// Start at the browser event, without counting form filling or WebDriver round trips.
// Wait for the DOM update and a paint before reading the end timestamp.
async function measure(name, action, selector, count = 1, expected = '') {
  await driver.executeScript((event, css, total, text) => {
    performance.clearResourceTimings()
    window.measurement = null
    document.addEventListener(event, () => {
      const start = performance.now()
      const observer = new MutationObserver(() => {
        const elements = document.querySelectorAll(css)
        if (elements.length !== total || !elements[0].textContent.includes(text)) return
        observer.disconnect()
        requestAnimationFrame(() => requestAnimationFrame(() => {
          const requests = performance.getEntriesByType('resource').filter(r => r.name.includes('/api/'))
          window.measurement = { elapsed: Math.ceil(performance.now() - start),
            http: requests.map(r => [new URL(r.name).pathname, Math.ceil(r.duration)]) }
        }))
      })
      observer.observe(document.body, { childList: true, subtree: true, attributes: true, characterData: true })
    }, { capture: true, once: true })
  }, name === 'search' ? 'input' : 'click', selector, count, expected)
  await action()
  const reading = await driver.wait(() => driver.executeScript('return window.measurement'), 65000, name)
  assert.ok(reading.http.length, 'Нет HTTP-запроса при замере ' + name)
  if (reading.elapsed > limits[name]) console.log(name, reading)
  measurements[name].push(reading.elapsed)
}

const link = id => '.subject a[href="#/cases/' + id + '"]'
const registry = () => click('nav.sections a[href="#/cases"]')
const back = () => click('.crumb a[href^="#/cases/"]')

test('отклик интерфейса и загрузка 50 МиБ', async () => {
  assert.equal(browser, 'chrome')
  await viewport(1366, 768)
  await initialLoad()
  const { DETECTIVE, AGENT } = await team('DETECTIVE', 'AGENT')
  const token = await session(DETECTIVE.login)
  const files = await prepare(DETECTIVE, AGENT, token)
  await login(DETECTIVE.login)
  for (let i = 0; i < 20; i++) {
    await measure('open', () => click(link(files.registry)), '.case-summary .prose', 1, 'Хищение имущества')
    await registry()
  }
  for (let i = 1; i <= 10; i++) {
    await click('.register-head button.primary')
    await fillCase('Дело о пропаже № ' + i, 'Свидетели опрошены')
    await measure('saveCase', submit, '.case-meta .status.NEW')
    await registry()
  }
  await click(link(files.work))
  for (let i = 1; i <= 10; i++) {
    await click('.case-summary a[href$="/evidence/new"]')
    await fillEvidence('Протокол ' + i)
    await measure('saveEvidence', submit, 'dialog .status.REGISTERED')
    await dismiss()
    await back()
    await click('.case-summary a[href$="/tasks/new"]')
    await fillTask('Проверка ' + i, AGENT)
    await measure('saveTask', submit, 'dialog .work-title .status.ASSIGNED')
    await dismiss()
    await back()
  }
  await registry()
  const search = '.registry-tools input[type=search]'
  for (let i = 0; i < 10; i++) {
    const title = i % 2 ? 'Осмотр вокзала' : 'Проверка ведомостей'
    await measure('search', () => type(search, title), '.subject a', 1, title)
  }
  await type(search, 'Проверка ведомостей')
  await click(link(files.graph))
  for (let i = 0; i < 10; i++) {
    await measure('graph', () => click('.tile[href$="/graph"]'), 'button.node', 200)
    await textIn('.legend', '199 связей')
    await click('[aria-label="Приблизить"]')
    await back()
  }
  await api('/cases/' + files.graph + '/evidence', token, { title: 'Дополнение', description: 'Ещё один лист',
    type: 'DOCUMENT', location: 'Вокзал', foundAt: '2026-03-01T12:00:00Z', importance: 'LOW' })
  await click('.tile[href$="/graph"]')
  await textIn('.notice.caution', '201 объект')
  assert.equal((await all('button.node')).length, 0)
  await type('.graph-search input', 'Дополнение')
  await textIn('.node-detail h2', 'Дополнение')
  assert.equal((await all('button.node')).length, 1)
  await registry()
  await type(search, 'Осмотр вокзала')
  await click(link(files.work))
  const bytes = Buffer.alloc(50 * 1024 * 1024, 65)
  const expected = createHash('sha256').update(bytes).digest('hex')
  for (let i = 1; i <= 3; i++) {
    await click('.case-summary a[href$="/evidence/new"]')
    await fillEvidence('Вложение ' + i)
    if (i === 1) {
      await attach('oversize.txt', Buffer.alloc(bytes.length + 1, 65))
      await textIn('dialog .notice.problem', 'размер превышает 50 МБ')
      assert.equal(await (await visible('dialog .dialog-actions .primary')).isEnabled(), false)
      assert.equal((await all('dialog .file')).length, 0)
    }
    await attach('list' + i + '.txt', bytes)
    assert.equal(await (await visible('dialog .dialog-actions .primary')).isEnabled(), true)
    await measure('upload', submit, 'dialog .attachments .file')
    await visible('dialog .status.REGISTERED')
    const path = new URL(await driver.getCurrentUrl()).hash.slice(1)
    const saved = await api(path, token)
    assert.equal(saved.files[0].size, bytes.length)
    assert.equal(saved.files[0].sha256, expected)
    await dismiss()
    await back()
  }
  const large = new FormData()
  const request = { title: 'Не должен сохраниться', type: 'DOCUMENT', description: 'Проверка ограничения',
    location: 'Вокзал', foundAt: '2026-03-01T10:00:00Z', importance: 'LOW' }
  large.append('request', new Blob([JSON.stringify(request)], { type: 'application/json' }))
  large.append('files', new Blob([bytes, '1'], { type: 'text/plain' }), 'oversize.txt')
  await api('/cases/' + files.work + '/evidence', token, large, 'POST', 413)
  assert.equal((await api('/cases/' + files.work, token)).evidenceCount, 13)
  await logout()
  await api('/auth/logout', token, null, 'POST')
  for (const [label, times] of Object.entries(measurements)) {
    const sorted = times.toSorted((a, b) => a - b)
    const p95 = sorted[Math.ceil(sorted.length * .95) - 1]
    console.log(JSON.stringify({ label, times, p95, max: sorted.at(-1), limit: limits[label] }))
  }
  for (const [label, times] of Object.entries(measurements)) {
    const sorted = times.toSorted((a, b) => a - b)
    const value = label === 'open' ? sorted[18] : sorted.at(-1)
    assert.ok(value <= limits[label], label + ' — ' + value + ' мс')
  }
})
