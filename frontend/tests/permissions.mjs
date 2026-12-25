import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'
import { createRequire } from 'node:module'
import { promisify } from 'node:util'
import { test } from 'node:test'
import { all, click, driver, login, logout, site, timeout, visible } from './browser.mjs'
import { api, choose, dismiss, session, submit, team, textIn, type } from './scenario.mjs'

const roles = ['DETECTIVE', 'INSPECTOR', 'ASSISTANT', 'AGENT', 'LAB_ANALYST', 'ADMIN']

async function checkPostman(agentToken, grantedId, otherId) {
  const origin = new URL(process.env.DIMS_API_URL || site)
  assert.equal(origin.protocol, 'https:')
  const require = createRequire(import.meta.url)
  const newman = require('newman')
  const variables = { agentToken, grantedId, otherId, port: origin.port || '443' }
  const { run } = await promisify(newman.run)({
    collection: require('../../tests/access/agent.postman_collection.json'),
    envVar: Object.entries(variables).map(([key, value]) => ({ key, value: String(value) })),
    reporters: [], ignoreRedirects: true, timeoutRequest: 20000,
  })
  assert.deepEqual(run.executions.map(row => row.response?.code), [200, 404])
  assert.equal(run.failures.length, 0)
  assert.equal(run.stats.assertions.total, 2)
  console.log('Postman — доступ к первому делу, отказ по второму')
}

async function checkPages(tokens, path, id) {
  // Столбцы соответствуют порядку ролей выше. Отдельно проверяем запрос без сеанса.
  const matrix = [
    ['/auth/me',          200, 200, 200, 200, 200, 200],
    ['/cases',            200, 200, 200, 403, 403, 403],
    ['/cases/search?q=1', 200, 200, 200, 403, 403, 403],
    ['/cases/staff',      200, 200, 403, 403, 403, 403],
    [path,                200, 200, 200, 200, 403, 403],
    [path + '/evidence',  200, 200, 200, 200, 403, 403],
    ['/field/evidence',   403, 403, 403, 200, 403, 403],
    [path + '/materials', 200, 200, 200, 403, 403, 403],
    [path + '/graph',     200, 403, 403, 403, 403, 403],
    [path + '/graph/scene-matches?evidenceId=1', 200, 403, 403, 403, 403, 403],
    [path + '/hypotheses', 200, 403, 403, 403, 403, 403],
    [path + '/reports',   200, 200, 403, 403, 403, 403],
    ['/tasks?caseId=' + id, 200, 200, 200, 200, 403, 403],
    ['/labs?caseId=' + id, 200, 200, 200, 403, 200, 403],
    ['/labs/substances',  403, 403, 403, 403, 200, 403],
    ['/notifications',    200, 200, 200, 200, 200, 200],
    ['/admin/users',      403, 403, 403, 403, 403, 200],
    ['/admin/cases',      403, 403, 403, 403, 403, 200],
    ['/admin/audit',      403, 403, 403, 403, 403, 200],
  ]
  for (const [url, ...codes] of matrix) {
    await api(url, null, null, 'GET', 401)
    for (const [index, role] of roles.entries()) {
      try {
        await api(url, tokens[role], null, 'GET', codes[index])
      } catch (error) {
        throw new Error(role + ' ' + url, { cause: error })
      }
    }
  }
}

test('права шести ролей, два дела, смена допуска и события в журнале', async () => {
  const people = await team(...roles.slice(0, -1))
  const tokens = { ADMIN: await session('admin') }
  for (const user of Object.values(people)) tokens[user.role] = await session(user.login)
  const { ADMIN, AGENT, DETECTIVE, INSPECTOR, ASSISTANT, LAB_ANALYST } = tokens
  const data = {
    title: "Багаж О'Коннора", description: 'Пропала сумка из камеры хранения',
    responsibleUserId: people.DETECTIVE.id, openedAt: '2026-03-01', priority: 'MEDIUM',
  }
  const first = await api('/cases', DETECTIVE, { ...data, memberIds: Object.values(people).map(user => user.id) })
  const other = await api('/cases', INSPECTOR, { ...data, title: 'Письмо из Йорка', responsibleUserId: people.INSPECTOR.id })
  const id = first.summary.id
  const path = '/cases/' + id
  const user = '/admin/users/' + people.AGENT.id
  assert.notEqual(first.summary.number, other.summary.number)
  assert.equal((await api(path, AGENT)).title, data.title)
  await api('/cases/' + other.summary.id, AGENT, null, 'GET', 404)
  if (process.env.DIMS_POSTMAN === 'true') await checkPostman(AGENT, id, other.summary.id)
  const rights = { role: 'ASSISTANT', caseIds: [id], version: 0 }
  await api(user + '/access', AGENT, rights, 'PUT', 403)
  await api(path, AGENT, { ...data, version: 0 }, 'PUT', 403)
  const assignment = { title: 'Осмотреть камеру', description: 'Опросить дежурного', assigneeId: people.AGENT.id,
    priority: 'HIGH', deadline: '2035-09-10T11:00:00Z' }
  await api(path + '/tasks', ASSISTANT, assignment)
  await checkPages(tokens, path, id)

  const description = "Карточка О'Коннора с надписью <b>выдано</b>"
  const item = await api(path + '/evidence', ASSISTANT, {
    title: 'Квитанция', type: 'DOCUMENT', description, foundAt: '2026-03-01T10:00:00Z', location: 'Вокзал', importance: 'HIGH',
  })
  assert.equal((await api(path + '/evidence', AGENT)).length, 0)
  await api(path + '/evidence/' + item.id, AGENT, null, 'GET', 404)
  assert.equal((await api('/cases?q=' + encodeURIComponent("О'Коннора"), DETECTIVE)).cases.total, 1)
  assert.equal((await api('/cases?q=' + encodeURIComponent('%_'), DETECTIVE)).cases.total, 0)
  assert.equal((await api('/cases?q=' + encodeURIComponent('Йорка'), DETECTIVE)).cases.total, 0)
  await login(people.DETECTIVE.login)
  await driver.get(new URL('#' + path + '/evidence/' + item.id, site).href)
  await textIn('dialog', description)
  assert.equal((await all('dialog .prose b')).length, 0)
  await click('.dialog-heading button')
  await logout()

  const options = { format: 'HTML', template: 'SECTIONS' }
  const { fingerprint } = await api(path + '/reports/preview', DETECTIVE, options)
  const approval = { options, fingerprint, confirmPending: false }
  for (const token of [AGENT, LAB_ANALYST, ASSISTANT, ADMIN]) {
    await api(path + '/reports', token, approval, 'POST', 403)
  }
  assert.equal((await api(path + '/reports', DETECTIVE)).length, 0)
  const assigned = await api(user + '/access', ADMIN, rights, 'PUT')
  assert.equal(assigned.user.role, 'ASSISTANT')
  await api('/auth/me', AGENT, null, 'GET', 401)
  const newSession = await session(people.AGENT.login)
  assert.equal((await api('/auth/me', newSession)).role, 'ASSISTANT')
  const notices = await api('/notifications', newSession)
  assert.ok(notices.notifications.items.some(row => row.type === 'ACCESS_CHANGED'))
  await api(user + '?version=' + assigned.user.version, ADMIN, null, 'DELETE')
  await api('/auth/me', newSession, null, 'GET', 401)
  assert.equal((await api(user, ADMIN)).user.status, 'BLOCKED')
  const journal = await api('/admin/audit?objectType=USER&size=100', ADMIN)
  const actions = journal.items.filter(row => row.objectId === people.AGENT.id).map(row => row.action)
  for (const action of ['USER_CREATED', 'LOGIN', 'ACCESS_CHANGED', 'USER_BLOCKED']) assert.ok(actions.includes(action), action)
  await login('admin')
  await click('nav.sections a[href="#/audit"]')
  await visible('table tbody')
  await logout()
  for (const token of [DETECTIVE, INSPECTOR, ASSISTANT, LAB_ANALYST, ADMIN]) {
    await api('/auth/logout', token, null, 'POST')
  }
})

test('регистрация, допуск, личная карточка, журнал и блокировка через интерфейс', async () => {
  const { DETECTIVE } = await team('DETECTIVE')
  const suffix = randomUUID().slice(0, 8)
  const username = 'staff-' + suffix
  const filtered = status => driver.wait(() => driver.executeScript((q, blocked) =>
    performance.getEntriesByType('resource').some(({ name }) => {
      const { pathname, searchParams } = new URL(name)
      return pathname === '/api/admin/users' && searchParams.get('q') === q &&
        (blocked ? searchParams.get('status') === 'BLOCKED' : searchParams.get('role') === 'ASSISTANT')
    }), username, status), timeout, 'Ответ на запрос с фильтрами')
  const fullName = 'Артур Дойл'
  const caseTitle = 'Посылка ' + suffix
  const detective = await session(DETECTIVE.login)
  await api('/cases', detective, { title: caseTitle, description: 'Почтовый вагон', priority: 'LOW',
    openedAt: '2026-03-01', responsibleUserId: DETECTIVE.id })
  await api('/auth/logout', detective, null, 'POST')
  await login('admin')
  await click('a[href="#/users/new"]')
  await type('dialog input[maxlength="250"]', fullName)
  await type('dialog input[minlength="3"]', username)
  await type('#new-password', process.env.DIMS_SAMPLE_PASSWORD)
  await choose('dialog select', 'AGENT')
  assert.equal(await driver.executeScript(password =>
    Object.values(sessionStorage).some(value => value.includes(password)), process.env.DIMS_SAMPLE_PASSWORD), false)
  await submit()
  await textIn('dialog .work-title', username)
  const account = new URL(await driver.getCurrentUrl()).hash
  assert.match(account, /^#\/users\/\d+$/)
  await textIn('dialog', 'Допусков нет')
  await click('dialog .dialog-actions .primary')
  await choose('dialog select', 'ASSISTANT')
  await type('dialog input[type=search]', caseTitle)
  await textIn('dialog .checks', caseTitle)
  assert.equal((await all('dialog .checks input')).length, 1)
  await click('dialog .checks input')
  await submit()
  await textIn('dialog .detail-block', caseTitle)
  await textIn('dialog dl', 'Ассистент')
  await dismiss()
  await logout()

  await login(username)
  await textIn('.subject a', caseTitle)
  await click('.tools .profile')
  await type('dialog input[maxlength="300"]', 'Лондон')
  await type('dialog input[maxlength="120"]:not([required])', 'Архивариус')
  await submit()
  await driver.wait(async () => !(await all('dialog[open]')).length, timeout)
  await click('.tools .profile')
  assert.equal(await (await visible('dialog input[maxlength="300"]')).getProperty('value'), 'Лондон')
  await click('dialog .dialog-actions .link')
  await visible('[name=login]')
  await login('admin')
  await type('.toolbar input[type=search]', username)
  await choose('select[aria-label="Роль"]', 'ASSISTANT')
  await filtered(false)
  await textIn('.records tbody', username)
  await driver.wait(async () => (await all('.records tbody tr')).length === 1, timeout)
  await click('.records tbody a[href="' + account + '"]')
  await textIn('dialog dl', 'Архивариус')
  await click('dialog a[href^="#/audit/"]')
  for (const action of ['Вход в систему', 'Обновление профиля', 'Выход из системы']) await textIn('.records tbody', action)
  await click('.records tbody button')
  await click('dialog a[href^="#/users/"]')
  await textIn('dialog .work-title', username)
  await click('dialog .dialog-actions button.danger')
  await textIn('dialog h2', 'Заблокировать пользователя')
  await click('dialog .dialog-actions button.danger')
  await textIn('.toast', 'Учётная запись заблокирована')
  await choose('select[aria-label="Статус"]', 'BLOCKED')
  await type('.toolbar input[type=search]', username)
  await filtered(true)
  await textIn('.records tbody', username)
  await driver.wait(async () => (await all('.records tbody tr')).length === 1, timeout)
  await click('.records tbody a[href="' + account + '"]')
  await visible('dialog .work-title .status.BLOCKED')
  assert.equal((await all('dialog .dialog-actions .primary')).length, 0)
  await dismiss()
  await logout()
})
