import assert from 'node:assert/strict'
import { test } from 'node:test'
import { all, browser, checkTargets, click, driver, login, logout, phone, site, timeout, visible } from './browser.mjs'
import { api, dismiss, fillEvidence, session, submit, team, textIn, type, verifyPhoto } from './scenario.mjs'

async function coordinates() {
  await click('dialog .field:has(input[placeholder]) button.link')
  await driver.wait(() => driver.executeScript(() =>
    document.querySelector('dialog input[placeholder]').value === '51.510000, -0.120000'), timeout, 'Координаты GPS')
}

async function reconnect() {
  const network = offline => driver.sendDevToolsCommand('Network.emulateNetworkConditions', {
    offline, latency: 0, downloadThroughput: -1, uploadThroughput: -1,
  })
  const start = await driver.executeScript('return performance.now()')
  await driver.sendDevToolsCommand('Network.enable', {})
  await network(true)
  try {
    await textIn('dialog .network', 'Повторить подключение')
    await submit()
    await visible('dialog .notice.problem')
    await textIn('dialog .network', 'Нестабильность сети, проверьте подключение к интернету')
    assert.ok(await driver.executeScript('return performance.now() - arguments[0] >= 5000', start))
    await checkTargets()
    assert.equal(await (await visible('dialog textarea')).getProperty('value'), 'Оттиск на внутренней стороне оконной рамы')
    await textIn('dialog .file', 'след.png')
    await click('dialog .network button')
  } finally {
    await network(false)
  }
  await driver.wait(async () => !(await all('.network')).length, timeout, 'Соединение восстановлено')
  await submit()
  await visible('dialog .case-meta .status.REGISTERED')
  await verifyPhoto()
}

test('360 px, смена темы, GPS, потеря сети, изменение улики и отправка результата', async () => {
  assert.notEqual(browser, 'firefox', 'Для имитации GPS и сети нужен Chromium')
  await phone()
  await driver.sendDevToolsCommand('Browser.grantPermissions', { origin: site.origin, permissions: ['geolocation'] })
  await driver.sendDevToolsCommand('Emulation.setGeolocationOverride', { latitude: 51.51, longitude: -0.12, accuracy: 10 })
  const { DETECTIVE, AGENT } = await team('DETECTIVE', 'AGENT')
  const detective = await session(DETECTIVE.login)
  const file = await api('/cases', detective, {
    title: 'Пропажа печати', openedAt: '2026-03-01', priority: 'HIGH', description: 'Пропала печать',
    responsibleUserId: DETECTIVE.id, memberIds: [AGENT.id],
  })
  const path = '/cases/' + file.summary.id
  await api(path + '/tasks', detective, { title: 'Осмотреть кабинет', description: 'Проверить окно',
    assigneeId: AGENT.id, priority: 'MEDIUM', deadline: '2035-09-10T11:00:00Z' })
  await login(AGENT.login)
  await textIn('.records tbody', 'Осмотреть кабинет')
  await checkTargets()
  await click('[aria-label="Тёмная тема"]')
  await visible('html[data-theme=dark]')
  await driver.navigate().refresh()
  await visible('html[data-theme=dark]')
  await click('.records tbody a')
  await checkTargets()
  await click('dialog [data-command=START]')
  await visible('dialog .status.IN_PROGRESS')
  await click('dialog a[href^="#/field/new/"]')
  await fillEvidence('След на окне', 'след.png')
  await coordinates()
  await checkTargets()
  await reconnect()
  await checkTargets()

  await click('dialog .dialog-actions button')
  const changed = 'Оттиск на внутренней стороне правой рамы'
  await type('dialog textarea', changed)
  await submit()
  await textIn('dialog .prose', changed)
  await click('dialog details summary')
  await textIn('dialog .entry', 'Оттиск на внутренней стороне оконной рамы')
  await dismiss()
  await checkTargets()
  const records = await api(path + '/evidence', detective)
  assert.equal(records.length, 1)
  assert.equal(records[0].description, changed)
  assert.equal(records[0].files.length, 1)
  assert.equal(records[0].coordinates.latitude, 51.51)

  await click('nav a[href="#/tasks"]')
  await click('.records tbody a')
  await click('dialog [data-command=SUBMIT]')
  await type('dialog textarea', 'Окно осмотрено, след изъят')
  await coordinates()
  await checkTargets()
  await submit()
  await visible('dialog .status.COMPLETED')
  await dismiss()
  await click('[aria-label="Светлая тема"]')
  await visible('html[data-theme=light]')
  await logout()
  const [task] = await api('/tasks?caseId=' + file.summary.id, detective)
  assert.equal(task.status, 'COMPLETED')
  assert.equal(task.coordinates.longitude, -0.12)
  await api('/auth/logout', detective, null, 'POST')
})
