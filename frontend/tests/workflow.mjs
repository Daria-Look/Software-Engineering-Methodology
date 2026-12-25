import assert from 'node:assert/strict'
import { test } from 'node:test'
import { all, checkWidth, click, driver, login, logout, timeout, visible } from './browser.mjs'
import { api, approve, attach, choose, createCase, dismiss, downloadReport, fillEvidence, fillTask, openCase, session, setDate,
  submit, team, textIn, type, verifyPhoto } from './scenario.mjs'

const title = 'Кража имущества'
const evidence = 'Отпечаток пальца'
const task = 'Осмотр места происшествия'
const observation = 'Следов взлома на окне нет'
const analysis = 'Дактилоскопия'
const conclusion = 'Отпечаток совпадает с контрольным образцом'
const assessment = 'След оставлен с внутренней стороны рамы'
const hypothesis = 'Вор вошёл через открытое окно'

async function recordEvidence() {
  await openCase(title)
  await click('.case-summary a[href$="/evidence/new"]')
  await fillEvidence(evidence, 'print.png')
  await submit()
  await visible('dialog .case-meta .status.REGISTERED')
  await verifyPhoto()
  await dismiss()
  await textIn('.records tbody', evidence)
}

async function assign(agent) {
  await openCase(title)
  await textIn('.tile[href$="/evidence"]', '1 запись')
  await click('.case-summary a[href$="/tasks/new"]')
  await fillTask(task, agent)
  await submit()
  await visible('dialog .work-title .status.ASSIGNED')
  await dismiss()
}

async function inspect() {
  await textIn('.records tbody', task)
  await click('.records tbody a')
  await click('dialog .case-link')
  await textIn('.case-summary', 'Из читального зала пропала рукопись')
  assert.equal((await all('.overview-title .actions, .case-tiles, a[href$="/reports"]')).length, 0)
  assert.equal((await all('.records tbody tr')).length, 1)
  await click('.records tbody a')
  await click('dialog [data-command=START]')
  await visible('dialog .status.IN_PROGRESS')
  await click('dialog [data-command=SUBMIT]')
  await type('dialog textarea', observation)
  await attach('empty.txt', '')
  await textIn('dialog .notice.problem', 'файл пуст')
  assert.equal(await (await visible('dialog .dialog-actions .primary')).isEnabled(), false)
  await click('dialog .notice.problem button.link')
  assert.equal(await (await visible('dialog .dialog-actions .primary')).isEnabled(), true)
  await attach('scene.txt', 'Окно осмотрено снаружи и изнутри.')
  await submit()
  await visible('dialog .work-title .status.COMPLETED')
  await dismiss()
}

async function reviewAndRequest(analyst) {
  await openCase(title)
  await click('.tile[href$="/tasks"]')
  await click('.records tbody a')
  await textIn('dialog', observation)
  await textIn('dialog .attachments', 'scene.txt')
  await click('[data-command=REVIEW]')
  await click('[data-command=ACCEPT]')
  await submit()
  await visible('dialog .work-title .status.ACCEPTED')
  await click('dialog .case-link')
  await click('.tile[href$="/evidence"]')
  await click('.records tbody a')
  await click('dialog a[href*="/labs/new/"]')
  await type('dialog input[maxlength="80"]', analysis)
  await type('dialog textarea', 'Совпадает ли след с образцом?')
  await setDate('dialog input[type="datetime-local"]', '2035-10-10T12:00')
  await choose('dialog select:not([required])', analyst.id)
  await submit()
  await visible('dialog .work-title .status.CREATED')
  await dismiss()
}

async function examine() {
  await textIn('.records tbody', analysis)
  await click('.records tbody a')
  await textIn('dialog', evidence)
  await submit()
  await visible('dialog .work-title .status.IN_PROGRESS')
  await submit()
  await type('dialog textarea[required]', conclusion)
  await attach('result.bin', 'Неподдерживаемый тип')
  await textIn('dialog .notice.problem', 'формат не поддерживается')
  assert.equal(await (await visible('dialog .dialog-actions .primary')).isEnabled(), false)
  await attach('lab.txt', 'Сопоставлено двенадцать признаков.')
  await submit()
  await visible('dialog .work-title .status.COMPLETED')
  await dismiss()
}

async function addFact(index, target, relation) {
  await click('dialog .stack > button.link')
  const parent = 'dialog fieldset.relation-form:nth-of-type(' + index + ')'
  const source = parent + ' .two:first-of-type label:first-child select'
  const selects = parent + ' select[required]'
  const inputs = await all(selects)
  assert.equal(inputs.length, 2, source)
  const options = await driver.executeScript((select, kind) => {
    const ids = [...select.options].map(option => option.value)
    return [ids.find(id => id.startsWith('EVIDENCE:')), ids.find(id => id.startsWith(kind + ':'))]
  }, inputs[0], target)
  await choose(parent + ' label:first-child select[required]', options[0])
  await choose(parent + ' label:nth-child(2) select[required]', options[1])
  await type(parent + ' input[maxlength="80"]', relation)
}

async function assessFindings(detective) {
  await openCase(title)
  await click('.tile[href$="/labs"]')
  await click('.records tbody a')
  await textIn('dialog', conclusion)
  await textIn('dialog', 'lab.txt')
  await submit()
  await click('dialog details summary')
  await textIn('dialog details', conclusion)
  await type('dialog textarea', assessment)
  const second = await session(detective.login)
  const [lab] = await api('/labs', second)
  const earlier = 'Отпечаток оставлен на раме'
  await api('/cases/' + lab.caseId + '/labs/' + lab.id + '/assessment', second,
    { version: lab.version, text: earlier }, 'PUT')
  await api('/auth/logout', second, null, 'POST')
  await submit()
  await click('dialog .notice.problem button')
  await textIn('dialog .notice.caution', earlier)
  assert.equal(await (await visible('dialog textarea')).getProperty('value'), assessment)
  assert.equal(await (await visible('dialog .dialog-actions .primary')).isEnabled(), false)
  await click('dialog .notice.caution button')
  await submit()
  await textIn('dialog .work-details', assessment)
  await textIn('dialog .work-details', conclusion)
  await textIn('dialog .work-details', detective.fullName)
  await click('dialog .case-link')
}

async function connectResults() {
  await click('.tile[href$="/graph"]')
  await visible('.node.LAB')
  await visible('.node.TASK')
  await click('#graph-actions .primary')
  await type('dialog input[maxlength="250"]', hypothesis)
  await type('dialog textarea', 'Рама не повреждена, на внутренней стороне найден след.')
  await addFact(1, 'TASK', 'Обнаружен при осмотре')
  await addFact(2, 'LAB', 'Проверен экспертом')
  await submit()
  await textIn('article h2', hypothesis)
  await textIn('.relations', 'Обнаружен при осмотре')
  await textIn('.relations', 'Проверен экспертом')
  assert.equal((await all('article .relations .SUPPORTS')).length, 2)
  await click('article .relation-head button')
  const fact = 'dialog .fact-option:first-child select'
  await choose(fact, '')
  await textIn('dialog .fact-picker legend', '(1)')
  await choose(fact, 'REFUTES')
  await submit()
  await visible('article .relations .REFUTES')
  assert.equal((await all('article .relations .SUPPORTS')).length, 1)
  await click('article .relation-head button')
  await choose(fact, 'SUPPORTS')
  await submit()
  await driver.wait(async () => (await all('article .relations .SUPPORTS')).length === 2, timeout)
  await click('.graph-tools .tabs button:first-child')
  await visible('.node.HYPOTHESIS')
  await textIn('.legend', '2 связи')
  await click('.node.EVIDENCE')
  await textIn('.node-detail', analysis)
  await textIn('.node-detail', task)
  await checkWidth()
  await click('.crumb a[href^="#/cases/"]')
}

test('расследование от открытия дела до загрузки отчёта инспектором', async t => {
  const people = await team('DETECTIVE', 'ASSISTANT', 'AGENT', 'LAB_ANALYST', 'INSPECTOR')
  const { DETECTIVE, ASSISTANT, AGENT, LAB_ANALYST, INSPECTOR } = people
  await login(DETECTIVE.login)
  const number = await createCase(title, 'Из читального зала пропала рукопись',
    [ASSISTANT, AGENT, LAB_ANALYST, INSPECTOR])
  t.diagnostic(number)
  await click('.overview-title button.primary')
  await visible('.case-meta .status.IN_PROGRESS')
  await logout()

  for (const [user, work] of [
    [ASSISTANT, recordEvidence], [DETECTIVE, () => assign(AGENT)], [AGENT, inspect],
    [DETECTIVE, () => reviewAndRequest(LAB_ANALYST)], [LAB_ANALYST, examine],
  ]) {
    await login(user.login)
    await work()
    t.diagnostic(user.role + ' — ' + user.fullName)
    await logout()
  }

  await login(DETECTIVE.login)
  await assessFindings(DETECTIVE)
  await connectResults()
  const terms = [title, evidence, analysis, conclusion, assessment, task, observation, hypothesis,
    'Подтверждает — ' + evidence, 'Обнаружен при осмотре', 'Проверен экспертом',
    ...Object.values(people).map(user => user.fullName)]
  const hash = await approve(terms)
  await click('.crumb a[href^="#/cases/"]')
  await click('.overview-title .actions button:last-child')
  await submit()
  await visible('.case-meta .status.CLOSED')
  await logout()

  await login(INSPECTOR.login)
  await openCase(title)
  await click('.tile[href$="/reports"]')
  await click('.saved-report')
  await driver.wait(async () => (await (await visible('.checksum code')).getText()) === hash, timeout)
  await downloadReport(hash, terms)
  await logout()
})
