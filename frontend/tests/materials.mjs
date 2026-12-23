import assert from 'node:assert/strict'
import { test } from 'node:test'
import { all, checkTargets, checkWidth, click, driver, login, logout, phone, timeout, visible } from './browser.mjs'
import { choose, createCase, dismiss, downloaded, fillEvidence, fillTask, setDate, submit, team, textIn, type } from './scenario.mjs'

const backToCase = '.crumb a[href^="#/cases/"]'
const name = 'Эмили Уэст'
const address = 'Читальный зал, северное окно'
const evidence = 'След на оконной раме'
const witness = 'До закрытия окно было заперто.'
const analysis = 'Сравнение отпечатков'

async function recordPerson() {
  await click('.tile[href$="/graph"]')
  await visible('.node.CASE')
  await click('#graph-actions button:nth-last-child(2)')
  await type('dialog input[maxlength="250"]', name)
  await type('dialog input[role="combobox"]', 'Свид')
  await click('dialog [role="option"]')
  await type('dialog textarea[maxlength="10000"]', 'Библиотекарь')
  await submit()
  await textIn('.node-detail h2', name)
  await click('.node-detail a[href*="/people/"]')
  await textIn('dialog .prose', 'Библиотекарь')
  await dismiss()
}

async function inspectScene() {
  await click('a[href$="/scenes/new"]')
  await type('dialog input[maxlength="2000"]', address)
  await type('dialog textarea', 'Оконная рама без повреждений.')
  await setDate('dialog input[type="datetime-local"]', '2026-03-01T09:00')
  const coords = 'dialog input[placeholder*="51.5074"]'
  await type(coords, '91, 0')
  await submit()
  await visible('dialog .notice.problem')
  assert.equal(await (await visible('dialog input[maxlength="2000"]')).getProperty('value'), address)
  await type(coords, '51.5103, -0.123')
  await submit()
  await textIn('dialog .dialog-content', '51.5103, -0.123')
  await dismiss()
}

async function interview() {
  await click('a[href$="/interviews/new"]')
  const id = await driver.executeScript('return arguments[0].options[1].value', await visible('dialog select'))
  await choose('dialog select', id)
  await setDate('dialog input[type="datetime-local"]', '2026-03-01T11:00')
  const score = 'dialog input[type="number"]'
  await type(score, '58')
  await type('dialog textarea', witness)
  await submit()
  await textIn('dialog .prose', witness)
  await click('dialog .dialog-actions button')
  assert.equal(await (await visible(score)).getProperty('value'), '58')
  await type(score, '85')
  await submit()
  await textIn('dialog .dialog-content', '85')
  await click('dialog a[href*="/people/"]')
  await textIn('dialog .prose', 'Библиотекарь')
  await click('dialog a[href*="/interviews/"]')
  await textIn('dialog .prose', witness)
  await checkWidth()
  await dismiss()
}

async function connectEvidence() {
  await click('.tile[href$="/graph"]')
  for (const kind of ['PERSON', 'LOCATION', 'INTERVIEW']) await visible('.node.' + kind)
  await click('#graph-actions button:last-child')
  await fillEvidence(evidence)
  await type('dialog input[maxlength="2000"]', address)
  await submit()
  await textIn('.node-detail h2', evidence)
  await textIn('.node-detail .scene-matches', address)
  await click('.node-detail .scene-matches button')
  await verifyProposal()
  await click('dialog .dialog-actions button[type=button]')
  await driver.wait(async () => !(await all('dialog[open]')).length, timeout, 'Отмена предложенной связи')
  assert.equal((await all('.node-detail .relations li')).length, 0)
  await click('.node-detail .actions button')
  const target = 'dialog .relation-form .two:first-of-type label:last-child select'
  const location = await driver.executeScript(
    'return [...arguments[0].options].find(option => option.value.startsWith("LOCATION:")).value', await visible(target))
  await choose(target, location)
  await type('dialog .relation-form input[maxlength="80"]', 'Обнаружен у окна')
  await submit()
  await textIn('.node-detail .relations', address)
  await textIn('.node-detail .relations', 'Обнаружен у окна')
  await click('.node-detail a[href*="/evidence/"]')
  await textIn('dialog .dialog-heading', evidence)
}

async function verifyProposal() {
  const form = 'dialog .relation-form'
  const source = await visible(form + ' .two:first-of-type label:first-child select')
  const target = await visible(form + ' .two:first-of-type label:last-child select')
  assert.match(await source.getProperty('value'), /^EVIDENCE:/)
  assert.match(await target.getProperty('value'), /^LOCATION:/)
  assert.equal(await (await visible(form + ' input[maxlength="80"]')).getProperty('value'), 'Место обнаружения')
  assert.equal(await (await visible(form + ' input[type=number]')).getProperty('value'), '')
}

async function requestLab(analyst) {
  await click('dialog a[href*="/labs/new/"]')
  await phone()
  const summary = await visible('dialog details summary')
  assert.equal(await driver.executeScript(element => {
    const range = document.createRange()
    range.selectNodeContents(element)
    return range.getClientRects().length
  }, summary), 1, 'Заголовок сведений о деле и улике должен умещаться в одну строку')
  await summary.click()
  for (const term of ['Недостача в библиотеке', 'Читальный зал', 'Оттиск на внутренней стороне оконной рамы']) {
    await textIn('dialog details', term)
  }
  await checkWidth()
  await summary.click()
  await type('dialog input[maxlength="80"]', analysis)
  const create = await driver.getCurrentUrl()
  await type('dialog textarea', 'Совпадают ли следы?')
  await setDate('dialog input[type="datetime-local"]', '2035-10-10T12:00')
  await choose('dialog select:not([required])', analyst.id)
  await submit()
  const number = await (await visible('dialog .work-title .number')).getText()
  await click('dialog a[href*="/evidence/"]')
  await visible('dialog .status.UNDER_EXAMINATION')
  await click('dialog a[href*="/labs/active/"]')
  await textIn('dialog .work-title', number)
  await driver.get(create)
  await textIn('dialog .notice.caution', number)
  assert.equal(await (await visible('dialog .dialog-actions .primary')).isEnabled(), false)
  await click('dialog .notice.caution a[href*="/labs/"]')
  await textIn('dialog .work-title', number)
  await click('dialog a.case-link[href^="#/cases/"]')
  return number
}

async function findMaterials() {
  await click('nav.sections a[href="#/cases"]')
  await type('.registry-tools input[type=search]', evidence)
  await visible('.empty a[href="#/cases/search"]')
  await checkTargets()
  await click('.empty a[href="#/cases/search"]')
  const search = '.material-search input'
  assert.equal(await (await visible(search)).getProperty('value'), evidence)
  await textIn('.records tr:first-child a', evidence)
  await textIn('.records tbody', 'Обнаружен у окна')
  await checkTargets()
  await click('.records a[href*="/scenes/"]')
  await textIn('dialog', address)
  await driver.navigate().back()
  await textIn('.records tbody', address)
  await type(search, 'Несуществующая фраза')
  await click('.material-search button[type=submit]')
  await textIn('.empty', 'Совпадений нет')
  await click('.material-search [aria-label="Очистить поиск"]')
  await type(search, name)
  await click('.material-search button[type=submit]')
  await visible('.records a[href*="/people/"]')
  await click('.records a[href*="/interviews/"]')
  await textIn('dialog .prose', witness)
  await dismiss()
  await click(backToCase)
}

async function chronology(number) {
  await click('.tile[href$="/reports"]')
  const panel = '.report-controls fieldset'
  await choose(panel + ' label:nth-child(1) select', 'CHRONOLOGY')
  await choose(panel + ' label:nth-child(2) select', 'TXT')
  await click(panel + ' .primary')
  await textIn(panel + ' .notice.caution', number)
  assert.equal(await (await visible(panel + ' .primary')).isEnabled(), false)
  await textIn('article.sheet', 'Данные ожидаются')
  await click(panel + ' input[type="checkbox"]')
  await click(panel + ' .primary')
  const hash = await (await visible('.checksum code')).getText()
  await click('.report-controls button.primary')
  const file = (await downloaded('.txt', hash)).toString()
  for (const term of [name, 'Хронология', address, evidence, witness, analysis, number, 'Данные ожидаются']) {
    assert.ok(file.includes(term), term)
  }
  assert.ok(file.indexOf(address) < file.indexOf(evidence) && file.indexOf(evidence) < file.indexOf(witness))
}

test('лицо, осмотр, опрос, ручная связь и хронология с незавершённой экспертизой', async () => {
  const { DETECTIVE, LAB_ANALYST } = await team('DETECTIVE', 'LAB_ANALYST')
  await login(DETECTIVE.login)
  await createCase('Опись рукописей', 'Недостача в библиотеке', [LAB_ANALYST])
  await recordPerson()
  await click('.tabs[aria-label="Материалы"] button:nth-child(2)')
  await inspectScene()
  await click('.tabs[aria-label="Материалы"] button:last-child')
  await interview()
  await click(backToCase)
  await connectEvidence()
  const number = await requestLab(LAB_ANALYST)
  await findMaterials()
  await chronology(number)
  await logout()
})

test('совпавший адрес в карточке улики становится связью только после проверки', async () => {
  const { DETECTIVE } = await team('DETECTIVE')
  await login(DETECTIVE.login)
  await createCase('Подменённый конверт', 'Пропажа письма из читального зала', [])
  await click('.tile[href$="/materials"]')
  await click('.tabs[aria-label="Материалы"] button:nth-child(2)')
  await inspectScene()
  await click(backToCase)
  await click('.case-summary a[href$="/evidence/new"]')
  await fillEvidence('Почтовая марка')
  await type('dialog input[maxlength="2000"]', address.toUpperCase())
  await submit()
  await textIn('dialog .scene-matches', 'Совпадает адрес')
  await phone()
  await checkTargets()
  await click('dialog .scene-matches button')
  await verifyProposal()
  await type('dialog .relation-form input[type=number]', '95')
  await submit()
  await textIn('dialog .dialog-heading', 'Почтовая марка')
  await dismiss()
  await click(backToCase)
  await click('.tile[href$="/graph"]')
  await click('.node.EVIDENCE')
  await textIn('.node-detail .relations', 'Место обнаружения')
  await textIn('.node-detail .relations', address)
  await checkTargets()
  await click('.node-detail .relations a[href*="/scenes/"]')
  await textIn('dialog', address)
  await checkTargets()
  await click('dialog a.case-link')
  await click('.tile[href$="/evidence"]')
  await click('.records tbody a')
  await textIn('dialog .dialog-heading', 'Почтовая марка')
  await click('dialog a.case-link')
  await textIn('.overview-title', 'Подменённый конверт')
  await logout()
})

test('отмена создания дела, ошибочный срок, переназначение и отмена поручения', async () => {
  const { DETECTIVE, AGENT, ASSISTANT } = await team('DETECTIVE', 'AGENT', 'ASSISTANT')
  await login(DETECTIVE.login)
  await click('.register-head button.primary')
  const title = 'dialog input[maxlength="250"]'
  await type(title, 'Черновая запись')
  await click('dialog .dialog-actions button[type="button"]')
  await driver.wait(async () => !(await all('dialog[open]')).length, timeout)
  assert.equal((await all('.subject a')).length, 0)
  await click('.register-head button.primary')
  assert.equal(await (await visible(title)).getProperty('value'), '')
  await dismiss()

  await createCase('Опись вещей', 'В ящике не хватает документов', [AGENT, ASSISTANT])
  await click('nav.sections a[href="#/tasks"]')
  await click('a[href="#/tasks/new"]')
  const search = 'dialog input[type="search"]'
  await type(search, 'Несуществующая опись')
  await textIn('dialog', 'Дела не найдены')
  await type(search, 'Опись вещей')
  await textIn('dialog .picker a', 'Опись вещей')
  await click('dialog .picker a')
  await fillTask('Проверка описи', AGENT)
  const deadline = 'dialog input[type="datetime-local"]'
  await setDate(deadline, '2026-02-01T10:00')
  await submit()
  const field = await visible(deadline)
  assert.ok(await field.getProperty('validationMessage'))
  assert.ok(await driver.executeScript('return arguments[0].validity.rangeUnderflow', field))
  await setDate(deadline, '2035-10-10T12:00')
  await submit()
  await visible('dialog .status.ASSIGNED')
  await textIn('dialog .work-details', AGENT.fullName)
  await click('dialog [data-command=REASSIGN]')
  await choose('dialog select', ASSISTANT.id)
  await submit()
  await textIn('dialog .work-details', ASSISTANT.fullName)
  await click('dialog [data-command=EXTEND_DEADLINE]')
  await setDate(deadline, '2036-10-10T12:00')
  await submit()
  await textIn('dialog .work-details', '2036')
  await click('dialog [data-command=CANCEL]')
  await submit()
  await visible('dialog .status.CANCELLED')
  assert.equal((await all('dialog [data-command]')).length, 0)
  await dismiss()
  await logout()
})
