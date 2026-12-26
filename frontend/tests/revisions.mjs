import assert from 'node:assert/strict'
import { test } from 'node:test'
import { Key } from 'selenium-webdriver'
import { all, click, driver, login, logout, timeout, visible } from './browser.mjs'
import { api, choose, dismiss, openCase, session, submit, team, textIn, type } from './scenario.mjs'

async function checkInboxContrast() {
  const ratios = await driver.executeScript(() => {
    function luminance(rgb) {
      const [r, g, b] = rgb.match(/\d+/g).map(channel => {
        const c = Number(channel) / 255
        return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4
      })
      return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }
    return ['.inbox button.link', '.notification.unread span', '.notification.unread small'].map(selector => {
      const el = document.querySelector(selector)
      let background = el
      while (getComputedStyle(background).backgroundColor === 'rgba(0, 0, 0, 0)') background = background.parentElement
      const fg = luminance(getComputedStyle(el).color)
      const bg = luminance(getComputedStyle(background).backgroundColor)
      return [selector, (Math.max(fg, bg) + 0.05) / (Math.min(fg, bg) + 0.05)]
    })
  })
  for (const [selector, ratio] of ratios) assert.ok(ratio >= 4.5, `${selector}: контраст ${ratio.toFixed(2)}`)
}

async function moveNode() {
  const node = await visible('.node.CASE')
  const x = () => driver.executeScript(el => parseFloat(el.style.left), node)
  const start = await x()
  await driver.actions().move({ origin: node }).press().move({ origin: node, x: 25, y: 7, duration: 250 }).release().perform()
  await driver.wait(async () => await x() > start + 10, timeout, 'Перетаскивание узла')
  const moved = await x()
  await node.sendKeys(Key.chord(Key.SHIFT, Key.ARROW_LEFT))
  await driver.wait(async () => await x() < moved, timeout, 'Перемещение с клавиатуры')
}

test('две версии графа, закрытие с поручением и возврат дела в работу', async () => {
  const { DETECTIVE, INSPECTOR, AGENT } = await team('DETECTIVE', 'INSPECTOR', 'AGENT')
  const detective = await session(DETECTIVE.login)
  const inspector = await session(INSPECTOR.login)
  const title = 'Пропажа ключей'
  const { summary } = await api('/cases', detective, { title, description: 'Ключи пропали из конторы',
    priority: 'LOW', openedAt: '2026-03-01', responsibleUserId: DETECTIVE.id, memberIds: [INSPECTOR.id, AGENT.id] })
  const path = '/cases/' + summary.id
  const evidence = { title: 'Отмычка', type: 'MATERIAL', description: 'Погнута', importance: 'HIGH',
    location: 'Контора', foundAt: '2026-03-01T10:00:00Z' }
  const first = await api(path + '/evidence', detective, evidence)
  await login(DETECTIVE.login)
  await openCase(title)
  await click('.tile[href$="/graph"]')
  await moveNode()

  await driver.executeScript(() => {
    window.graphUpdates = []
    window.addEventListener('casebook:graph', event => window.graphUpdates.push(event.detail))
  })
  const other = await api('/cases', inspector, { title: 'Отдельное дело', description: 'Пропажа печати',
    priority: 'LOW', openedAt: '2026-03-01', responsibleUserId: INSPECTOR.id, memberIds: [] })
  await api('/cases/' + other.summary.id + '/status', inspector, { status: 'IN_PROGRESS', version: 0 }, 'PUT')
  await api(path + '/materials/scenes', detective, { address: 'Контора', description: 'Открыт сейф' })
  await visible('.node.LOCATION')
  assert.deepEqual(await driver.executeScript('return window.graphUpdates'), [summary.id])

  await click('#graph-actions .primary')
  await type('dialog input[maxlength="250"]', 'Замок открыли без ключа')
  const reasoning = 'В замке остался металлический обломок'
  await type('dialog textarea', reasoning)
  const second = await api(path + '/evidence', detective, { ...evidence, title: 'Обломок' })
  await submit()
  await textIn('dialog .conflict', 'Обломок')
  assert.equal(await (await visible('dialog textarea')).getProperty('value'), reasoning)
  assert.equal(await (await visible('dialog .dialog-actions .primary')).isEnabled(), false)
  assert.equal((await api(path + '/hypotheses', detective)).hypotheses.length, 0)
  await click('dialog .conflict > button')
  await submit()
  await visible('article .status.DRAFT')
  await click('article .relation-head button')
  await choose('dialog .two select', 'ACTIVE')
  await submit()
  await visible('article .status.ACTIVE')
  await api(path + '/hypotheses', inspector, null, 'GET', 403)
  await click('.crumb a[href^="#/cases/"]')
  await logout()

  await login(AGENT.login)
  await click('.bell')
  await visible('.notification.unread')
  await checkInboxContrast()
  await dismiss()
  await click('[aria-label="Тёмная тема"]')
  await visible('html[data-theme=dark]')
  await click('.bell')
  await visible('.notification.unread')
  await checkInboxContrast()
  await click('.inbox button.link')
  await driver.wait(async () => (await all('.notification.unread')).length === 0, timeout)
  await dismiss()
  await click('[aria-label="Светлая тема"]')
  const task = await api(path + '/tasks', detective, { title: 'Сверить ключи', description: 'Опросить сторожа',
    priority: 'HIGH', assigneeId: AGENT.id, deadline: '2035-09-10T11:00:00Z' })
  await textIn('.bell', '1')
  await click('.bell')
  await textIn('.notification.unread', task.title)
  await driver.executeScript(() => {
    const request = window.fetch
    const pending = new Promise(resolve => { window.finishRead = resolve })
    window.fetch = async (url, options) => {
      if (String(url).startsWith('/api/notifications/read?')) {
        window.fetch = request
        await pending
      }
      return request(url, options)
    }
  })
  await click('.notification.unread')
  assert.equal(await (await visible('.dialog-heading button')).isEnabled(), false)
  await driver.executeScript(() => window.finishRead())
  await textIn('dialog .dialog-heading', task.title)
  await textIn('dialog .work-title .number', task.number)
  await textIn('dialog .work-details .prose', task.description)
  assert.equal((await all('dialog[open]')).length, 1)
  await dismiss()
  await logout()

  await login(INSPECTOR.login)
  await openCase(title)
  await click('.overview-title .actions button:last-child')
  await textIn('dialog', 'Остались незавершённые работы')
  assert.equal(await (await visible('dialog .dialog-actions .primary')).isEnabled(), false)
  await click('dialog input[type=checkbox]')
  await submit()
  await visible('.case-meta .status.CLOSED')
  const closed = await api(path, inspector)
  assert.ok(closed.closedAt)
  assert.equal(closed.closedBy, INSPECTOR.id)
  await api(path + '/evidence', detective, evidence, 'POST', 409)
  await click('.tile[href$="/hypotheses"]')
  await textIn('article .prose', reasoning)
  assert.equal((await all('article .relation-head button')).length, 0)
  await click('.crumb a[href^="#/cases/"]')
  await click('.tile[href$="/evidence"]')
  for (const row of [first, second]) await textIn('.records tbody', row.inventoryNumber)
  await click('.crumb a[href^="#/cases/"]')
  await click('.overview-title .actions button:last-child')
  await submit()
  await visible('.case-meta .status.IN_PROGRESS')
  assert.equal((await all('.tile[href$="/hypotheses"]')).length, 0)
  await api(path + '/hypotheses', inspector, null, 'GET', 403)
  assert.equal((await api(path + '/evidence', detective)).length, 2)
  await logout()
  for (const token of [detective, inspector]) await api('/auth/logout', token, null, 'POST')
})

test('сохранение и удаление черновика при выходе, изоляция между сотрудниками', async () => {
  const { DETECTIVE, INSPECTOR } = await team('DETECTIVE', 'INSPECTOR')
  const title = 'Черновик без номера'
  const field = 'dialog input[maxlength="250"]'
  const edit = '.register-head button.primary'
  const value = async () => (await visible(field)).getProperty('value')
  async function leave(keep) {
    await click('.tools .profile')
    await click('dialog .dialog-actions .link')
    const box = await visible('dialog input[type=checkbox]')
    if (await box.isSelected() !== keep) await box.click()
    await click('dialog .dialog-actions .primary')
    await visible('[name=login]')
  }
  await login(DETECTIVE.login)
  await click(edit)
  await type(field, title)
  await dismiss()
  await leave(true)
  await login(INSPECTOR.login)
  await click(edit)
  assert.equal(await value(), '')
  await dismiss()
  await logout()
  await login(DETECTIVE.login)
  await click(edit)
  assert.equal(await value(), title)
  await dismiss()
  await leave(false)
  await login(DETECTIVE.login)
  await click(edit)
  assert.equal(await value(), '')
  await dismiss()
  await logout()
})
