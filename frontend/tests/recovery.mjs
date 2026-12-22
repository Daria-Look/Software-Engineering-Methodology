import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { createHash, randomUUID } from 'node:crypto'
import { after, before, test } from 'node:test'
import { fileURLToPath } from 'node:url'
import { all, click, driver, login, site, visible } from './browser.mjs'
import { api, createCase, dismiss, downloaded, fillEvidence, session, submit, team, textIn } from './scenario.mjs'

const root = fileURLToPath(new URL('../..', import.meta.url))
const source = 'casebook-drill-' + randomUUID().slice(0, 12)
const copy = source + '-copy'
const restored = new URL(site)
restored.port = String(Number(site.port) + 1)
const endpoint = process.env.DOCKER_HOST || execFileSync('docker',
  ['context', 'inspect', '--format', '{{.Endpoints.docker.Host}}'], { encoding: 'utf8' }).trim()
assert.match(endpoint, /^(npipe|unix):/, 'Проверка разрешена только на локальном Docker')
assert.equal(site.protocol, 'https:')
assert.equal(new URL(process.env.DIMS_API_URL).origin, site.origin)
assert.ok(Number(site.port) > 1024 && restored.port !== site.port)

function compose(project, ...command) {
  const files = ['-f', 'compose.yaml']
  if (project === copy) files.push('-f', 'tests/recovery/compose.yaml')
  return execFileSync('docker', ['compose', '-p', project, ...files, ...command], {
    cwd: root, encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'],
    env: { ...process.env, DIMS_SUBSTANCES_URL: '', DIMS_RECOVERY_SOURCE: source,
      DIMS_HTTPS_PORT: project === copy ? restored.port : site.port },
  }).trim()
}

const up = ['up', '-d', '--no-build', '--pull', 'never', '--wait', '--wait-timeout', '240']
const cleanup = ['--profile', 'tools', 'down', '--volumes']

before(() => {
  compose(source, 'build', 'app', 'backup', 'restore')
  compose(source, ...up, 'db', 'app', 'backup')
})
after(() => {
  try {
    compose(copy, ...cleanup)
  } finally {
    compose(source, ...cleanup)
    for (const service of ['app', 'backup', 'restore']) {
      try {
        execFileSync('docker', ['image', 'rm', '--no-prune', source + '-' + service + ':latest'], { stdio: 'pipe' })
      } catch (reason) {
        if (!reason.stderr.toString().includes('No such image')) throw reason
      }
    }
  }
})

const title = 'Исчезновение описи'
const name = i => 'Страница ' + i
const content = i => 'Протокол приёма за март. Лист ' + i
const assessment = 'Чернила соответствуют дате в журнале'

async function inspect(count) {
  await textIn('.records tbody', name(1))
  assert.equal((await all('.records tbody tr')).length, count)
  for (let index = 1; index <= count; index++) {
    await textIn('.records tbody', name(index))
    const selector = await driver.executeScript(title =>
      Array.from(document.querySelectorAll('.records tbody a')).find(el => el.innerText === title)?.hash, name(index))
    assert.ok(selector, name(index))
    await click('.records tbody a[href="' + selector + '"]')
    await click('dialog .attachments .file')
    await downloaded('.txt', createHash('sha256').update(content(index)).digest('hex'))
    await dismiss()
  }
}

function result(data, text) {
  const form = new FormData()
  form.append('request', new Blob([JSON.stringify(data)], { type: 'application/json' }))
  form.append('files', new Blob([text], { type: 'text/plain' }), 'conclusion.txt')
  return form
}

async function addFindings(people, path) {
  const detective = await session(people.DETECTIVE.login)
  const analyst = await session(people.LAB_ANALYST.login)
  const agent = await session(people.AGENT.login)
  const deadline = '2035-09-10T11:00:00Z'
  const task = await api(path + '/tasks', detective, {
    title: 'Проверить опись', description: 'Сверить записи', priority: 'HIGH', deadline, assigneeId: people.AGENT.id,
  })
  const commands = path + '/tasks/' + task.id + '/commands'
  const work = await api(commands, agent, { action: 'START', version: task.version })
  await api(commands, agent, result({ action: 'SUBMIT', version: work.version, text: 'Сверено' }, 'Опись полна'))
  const [evidence] = await api(path + '/evidence', detective)
  const lab = await api(path + '/labs', detective, {
    evidenceId: evidence.id, analysisType: 'Чернила', questions: 'Давность записи', analystId: people.LAB_ANALYST.id, deadline,
  })
  const request = path + '/labs/' + lab.id
  const accepted = await api(request + '/accept', analyst, { version: lab.version }, 'PUT')
  const completed = await api(request + '/result', analyst,
    result({ version: accepted.version, conclusion: 'За один день' }, 'Записи свежие'))
  await api(request + '/assessment', detective, { version: completed.version, text: assessment }, 'PUT')
  const options = { format: 'HTML', template: 'SECTIONS' }
  const { fingerprint } = await api(path + '/reports/preview', detective, options)
  const report = await api(path + '/reports', detective, { options, fingerprint, confirmPending: false })
  for (const token of [agent, analyst, detective]) await api('/auth/logout', token, null, 'POST')
  return report.file.sha256
}

function checkFiles(project, count) {
  const query = sql => compose(project, 'exec', '-T', 'db', 'psql', '-XAt', '-U', 'casebook', '-c', sql)
  assert.equal(query('select assessment from lab_requests'), assessment)
  const totals = query('select count(evidence_id), count(task_id), count(lab_result_id), count(report_id) from attachments')
  assert.equal(totals, count + '|1|1|1')
  const hashes = query('select sha256, storage_path from attachments order by id').split(/\r?\n/)
  const paths = hashes.map(row => {
    assert.match(row, /^[a-f0-9]{64}\|(?:uploads|reports)\/[a-f0-9-]{36}$/)
    return row.split('|')[1]
  })
  const files = compose(project, 'exec', '-T', '-w', '/var/dims', 'app', 'sha256sum', ...paths)
  assert.deepEqual(files.split(/\r?\n/), hashes.map(row => row.replace('|', '  ')))
}

test('отказ БД, аварийное завершение приложения и восстановление из копии', async t => {
  const people = await team('DETECTIVE', 'LAB_ANALYST', 'AGENT')
  const { DETECTIVE, LAB_ANALYST, AGENT } = people
  await login(DETECTIVE.login)
  await createCase(title, 'Исчезла книга учёта', [LAB_ANALYST, AGENT])
  await click('.tile[href$="/evidence"]')
  await visible('.page-title a[href$="/new"]')
  const route = new URL(await driver.getCurrentUrl()).hash
  for (let i = 1; i <= 3; i++) {
    await click('.page-title a[href$="/new"]')
    await fillEvidence(name(i), i + '.txt', content(i))
    await submit()
    await visible('dialog .status.REGISTERED')
    await dismiss()
  }
  const path = route.slice(1, -'/evidence'.length)
  const sha = await addFindings(people, path)
  checkFiles(source, 3)
  const snapshot = compose(source, 'exec', '-T', '-u', 'dims', 'backup', '/usr/local/bin/backup')
  assert.match(snapshot, /^\d{8}T\d{6}Z$/)
  await click('.page-title a[href$="/new"]')
  await fillEvidence(name(4), '4.txt', content(4))
  compose(source, 'stop', 'db')
  await submit()
  await visible('dialog .notice.problem')
  assert.equal((await all('dialog .status.REGISTERED')).length, 0)
  assert.equal(await (await visible('dialog input[maxlength="250"]')).getAttribute('value'), name(4))
  compose(source, ...up, 'db')
  await submit()
  await visible('dialog .status.REGISTERED')
  await dismiss()

  const restart = performance.now()
  compose(source, 'kill', '-s', 'SIGKILL', 'app')
  compose(source, ...up, 'app')
  await driver.navigate().refresh()
  await inspect(4)
  checkFiles(source, 4)
  t.diagnostic('Spring Boot и семь файлов — ' + Math.ceil((performance.now() - restart) / 1000) + ' с')

  const damaged = '20000101T000000Z'
  const invalidDump = '20000101T000001Z'
  compose(source, 'exec', '-T', '-u', 'dims', '-w', '/var/backups/dims', 'backup', 'sh', '-ec',
    `cp -R "$1" "$2"
     echo altered >> "$2/db.dump"
     cp -R "$1" "$3"
     cd "$3"
     echo invalid > db.dump
     sha256sum db.dump files.list files.sha256 files.tar.gz > SHA256SUMS`, 'sh', snapshot, damaged, invalidDump)
  const start = performance.now()
  compose(copy, ...up, 'db')
  const restore = name => compose(copy, 'run', '--rm', '--no-deps', 'restore', name)
  assert.throws(() => restore(damaged), error => /FAILED|did NOT match/.test(error.stdout + error.stderr))
  assert.throws(() => restore(invalidDump), error => error.stderr.includes('pg_restore: error'))
  restore(snapshot)
  assert.throws(() => restore(snapshot), /empty database/)
  compose(copy, ...up, 'app')
  restored.hash = route
  await driver.get(restored.href)
  await login(DETECTIVE.login)
  await inspect(3)
  checkFiles(copy, 3)
  await driver.get(new URL('#' + path + '/reports', restored).href)
  await click('.saved-report')
  await textIn('.checksum code', sha)
  await click('.report-controls button.primary')
  assert.ok((await downloaded('.html', sha)).toString().includes(assessment))
  const elapsed = Math.ceil((performance.now() - start) / 1000)
  t.diagnostic('Восстановление с проверкой файлов — ' + elapsed + ' с')
  assert.ok(elapsed <= 4 * 3600)
  assert.equal(compose(source, 'exec', '-T', 'backup', 'cat', '/etc/dims/cron/dims'),
    '15 2 * * * /usr/local/bin/backup')
})
