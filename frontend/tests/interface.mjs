import assert from 'node:assert/strict'
import { test } from 'node:test'
import { all, browser, checkWidth, click, driver, login, logout, timeout, visible } from './browser.mjs'
import { approve, dismiss, downloadReport, fillCase, fillEvidence, openCase, submit, team, textIn, type,
  verifyPhoto, viewport } from './scenario.mjs'

async function verifyControls() {
  await checkWidth()
  const defects = await driver.executeScript(() => {
    const scope = document.querySelector('dialog[open]') || document.body
    const buttons = [...scope.querySelectorAll('button:not(:disabled), .button, input:not([hidden]), select, textarea')]
      .filter(el => !el.closest('details:not([open])') && el.offsetWidth && el.offsetHeight)
    function visibleRect(el) {
      const { left, right, top, bottom } = el.getBoundingClientRect()
      const rect = { left, right, top, bottom }
      for (let parent = el.parentElement; parent && parent !== scope; parent = parent.parentElement) {
        const area = parent.getBoundingClientRect()
        const style = getComputedStyle(parent)
        if (style.overflowY !== 'visible') {
          rect.top = Math.max(rect.top, area.top)
          rect.bottom = Math.min(rect.bottom, area.bottom)
        }
        if (style.overflowX !== 'visible') {
          rect.left = Math.max(rect.left, area.left)
          rect.right = Math.min(rect.right, area.right)
        }
      }
      return rect
    }
    const rects = new Map(buttons.map(button => [button, visibleRect(button)]))
    const problems = []
    for (const [i, button] of buttons.entries()) {
      const rect = rects.get(button)
      const name = button.getAttribute('aria-label') || button.textContent.trim() || button.type
      if (rect.left < -1 || rect.right > innerWidth + 1) problems.push(name + ' выходит за границу')
      if (button.matches('button, .button') && button.scrollWidth > button.clientWidth + 2) {
        problems.push(name + ' обрезан')
      }
      for (const prev of buttons.slice(0, i)) {
        if (button.contains(prev) || prev.contains(button)) continue
        const other = rects.get(prev)
        const overlap = Math.min(rect.right, other.right) - Math.max(rect.left, other.left)
        const height = Math.min(rect.bottom, other.bottom) - Math.max(rect.top, other.top)
        if (overlap > 2 && height > 2) problems.push(name + ' перекрывает ' + (prev.textContent.trim() || prev.type))
      }
    }
    return problems
  })
  assert.deepEqual(defects, [])
}

async function editAndCancel(title) {
  const edit = '.overview-title .actions button:nth-child(2)'
  const input = 'dialog textarea'
  const description = 'Ларец пропал из закрытой витрины'
  await openCase(title)
  await click(edit)
  await type(input, description)
  await submit()
  await textIn('.case-summary .prose', description)
  await driver.navigate().refresh()
  await textIn('.case-summary .prose', description)
  await click(edit)
  await type(input, 'Несохранённая версия')
  await click('dialog .dialog-actions button[type=button]')
  await textIn('.case-summary .prose', description)
  await driver.executeScript(() => {
    window.closePositions = []
    const observer = new MutationObserver(() => {
      const close = document.querySelector('dialog[open] .dialog-heading button')
      if (!close) return
      window.closePositions.push(close.getBoundingClientRect().top)
      if (document.querySelector('dialog .membership summary')) observer.disconnect()
    })
    observer.observe(document.body, { childList: true, subtree: true, attributes: true })
  })
  await click(edit)
  assert.equal(await (await visible(input)).getAttribute('value'), description)
  await visible('dialog .membership summary')
  const positions = await driver.executeScript('return window.closePositions')
  assert.ok(positions.length && Math.max(...positions) - Math.min(...positions) <= 1,
    'Загрузка списка сотрудников сдвинула кнопку закрытия на ' + (Math.max(...positions) - Math.min(...positions)) + ' px')
  await dismiss()
}

async function evidenceWithPhoto() {
  await click('.case-summary a[href$="/evidence/new"]')
  await fillEvidence('Отпечаток пальца', 'print.png')
  await verifyControls()
  await driver.executeScript(() => {
    window.sawProgress = false
    const observer = new MutationObserver(records => {
      if (records.some(record => Array.from(record.addedNodes).some(node =>
        node.querySelector?.('progress') || node.matches?.('progress')))) {
        window.sawProgress = true
        observer.disconnect()
      }
    })
    observer.observe(document.querySelector('dialog'), { childList: true, subtree: true })
  })
  await submit()
  await visible('dialog .case-meta .status.REGISTERED')
  assert.equal(await driver.executeScript('return window.sawProgress'), true, 'Индикатор отправки файла')
  const closeTop = async () => driver.executeScript(() =>
    document.querySelector('.dialog-heading button').getBoundingClientRect().top)
  const before = await closeTop()
  await verifyPhoto()
  assert.ok(Math.abs(await closeTop() - before) <= 1, 'После скачивания файла кнопка закрытия сдвинулась')
  await dismiss()
  await textIn('.records tbody', 'Отпечаток пальца')
  assert.equal((await all('.toast')).length, 0, 'Уведомление из закрытого окна не должно появиться повторно')
  await click('.crumb a:last-of-type[href^="#/cases/"]')
}

async function graph() {
  await click('.tile[href$="/graph"]')
  await visible('.node.EVIDENCE')
  const before = await (await visible('.board-controls span')).getText()
  await click('[aria-label="Приблизить"]')
  await driver.wait(async () => (await (await visible('.board-controls span')).getText()) !== before,
    timeout, 'Приближение должно изменить масштаб графа')
  await click('[aria-label="Показать весь граф"]')
  await click('.node.EVIDENCE')
  await textIn('.node-detail h2', 'Отпечаток пальца')
  await driver.wait(() => driver.executeScript(() => {
    const heading = document.querySelector('.node-detail h2')
    const description = document.querySelector('.node-detail .prose')
    return heading.getBoundingClientRect().top >= 0 && description.getBoundingClientRect().bottom <= innerHeight
  }), timeout, 'Карточка выбранного узла должна быть видна без ручной прокрутки')
  await checkWidth()
  await click('.crumb a[href^="#/cases/"]')
}

for (const [width, height] of [[1280, 720], [1366, 768], [1920, 1080]]) {
  test(browser + ' ' + width + '×' + height + ' — дело, правки, фото, граф, поиск, отчёт', async () => {
    await viewport(width, height)
    const { DETECTIVE } = await team('DETECTIVE')
    await login(DETECTIVE.login)
    await click('.register-head button.primary')
    await visible('dialog summary')
    await submit()
    const invalid = await all('dialog :is(input,textarea):invalid')
    assert.ok(invalid.length >= 2)
    for (const input of invalid) assert.ok(await input.getProperty('validationMessage'))
    const title = 'Пропажа ларца'
    await fillCase(title, 'Исчез ларец')
    await click('dialog summary')
    await verifyControls()
    await click('dialog summary')
    await verifyControls()
    await driver.executeScript(button => {
      performance.clearResourceTimings()
      button.click()
      button.click()
    }, await visible('dialog .dialog-actions .primary'))
    await visible('.case-summary .status.NEW')
    const sends = await driver.executeScript(() => performance.getEntriesByType('resource')
      .filter(entry => new URL(entry.name).pathname === '/api/cases' && !new URL(entry.name).search).length)
    assert.equal(sends, 1, 'Двойное нажатие отправляет только один запрос')
    await verifyControls()
    await editAndCancel(title)
    await evidenceWithPhoto()
    await graph()
    await click('nav.sections a[href="#/cases"]')
    const search = '.registry-tools input[type=search]'
    await type(search, 'несуществующеедело')
    await textIn('.empty', 'Дел по этим условиям нет')
    assert.equal((await all('.subject a')).length, 0)
    await type(search, title)
    await textIn('.subject a', title)
    assert.equal((await all('.subject a')).length, 1)
    await click('.subject a')
    const terms = [title, 'Ларец пропал из закрытой витрины', 'Отпечаток пальца', DETECTIVE.fullName]
    const sha = await approve(terms)
    await textIn('.report-controls [role=status]', 'Утверждён')
    assert.equal((await all('.toast')).length, 0, 'Уведомление не должно перекрывать отчёт')
    await downloadReport(sha, terms)
    await verifyControls()
    await logout()
  })
}
