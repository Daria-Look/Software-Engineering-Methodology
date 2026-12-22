import { spawn, execFileSync } from 'node:child_process'
import { once } from 'node:events'
import { readFile, writeFile } from 'node:fs/promises'
import { join } from 'node:path'

const template = await readFile(new URL('Investigation.jmx', import.meta.url), 'utf8')
const fixture = await readFile(new URL('dataset.sql', import.meta.url), 'utf8')
const { COMPOSE_PROJECT_NAME, JMETER_HOME, DIMS_HTTPS_PORT } = process.env
const endpoint = process.env.DOCKER_HOST || execFileSync('docker',
  ['context', 'inspect', '--format', '{{.Endpoints.docker.Host}}'], { encoding: 'utf8' }).trim()
if (!/^(npipe|unix):/.test(endpoint)) throw new Error('Для проверки нужен локальный Docker')
if (!JMETER_HOME || !COMPOSE_PROJECT_NAME || !/^\d{1,5}$/.test(DIMS_HTTPS_PORT)) {
  throw new Error('Задайте JMETER_HOME, COMPOSE_PROJECT_NAME и локальный порт DIMS_HTTPS_PORT')
}

export function sql(statement, options = []) {
  const args = ['compose', '-p', COMPOSE_PROJECT_NAME, '-f', 'compose.yaml', '-f', 'tests/load/compose.yaml',
    'exec', '-T', 'db', 'psql', '-XqAt', '-v', 'ON_ERROR_STOP=1', '-U', 'casebook', '-d', 'casebook_load_test', ...options]
  return execFileSync('docker', args, { input: statement, encoding: 'utf8' }).trim()
}

export async function request(path, token, body, method = body ? 'POST' : 'GET', expected = [200, 201]) {
  const response = await fetch('https://127.0.0.1:' + DIMS_HTTPS_PORT + path, {
    method, redirect: 'error', signal: AbortSignal.timeout(30000),
    headers: { 'Content-Type': 'application/json', ...(token && { Authorization: 'Bearer ' + token }) },
    body: body && JSON.stringify(body),
  })
  if (!expected.includes(response.status)) throw new Error(method + ' ' + path + ' → ' + response.status)
  return response.status === 204 ? undefined : response.json()
}

export async function login(login) {
  const password = login === 'admin' ? process.env.DIMS_ADMIN_PASSWORD : process.env.DIMS_SAMPLE_PASSWORD
  if (!password) throw new Error('Нужны DIMS_ADMIN_PASSWORD и DIMS_SAMPLE_PASSWORD')
  const session = await request('/api/auth/login', '', { login, password })
  return session.token
}

export async function prepare(cases, workers) {
  const first = sql("select count(*) from users where login = 'measure1'")
  const admin = await login('admin')
  if (first === '0') {
    await request('/api/admin/users', admin, {
      login: 'measure1', fullName: 'Детектив 1', role: 'DETECTIVE', caseIds: [],
      password: process.env.DIMS_SAMPLE_PASSWORD,
    })
  }
  console.log(sql(fixture, ['-v', 'cases=' + cases, '-v', 'workers=' + workers]))
  return admin
}

// Allow 15 seconds for thread startup and shutdown outside each measured hold.
export const stages = {
  check: [], volume: [],
  load: [[0, 10], [60, 20], [120, 30], [180, 40], [240, 50]],
  stress: [[0, 50], [315, 75], [630, 100], [945, 125], [1260, 150], [1575, 50]],
}

function plan(mode) {
  const start = template.indexOf('      <ThreadGroup ')
  const end = template.lastIndexOf('      </hashTree>') + '      </hashTree>'.length
  const group = template.slice(start, end)
  let offset = 0
  const schedule = stages[mode].length ? stages[mode] : [[0, 1]]
  const groups = schedule.filter(([_, users], i) => !i || users > schedule[i - 1][1])
  const blocks = groups.map(([delay, users], i) => {
    const count = users - offset
    const stop = mode === 'load' ? 855 : mode === 'stress' ? (i === 0 ? 1890 : 1575) : 0
    const xml = group
      .replace('testname="Investigators"', 'testname="Investigators-' + (i + 1) + '"')
      .replace("Integer.parseInt(props.getProperty('offset', '0'))", String(offset))
      .replace('${__P(workers,1)}', String(count))
      .replace('${__P(ramp,1)}', String(Math.min(5, Math.ceil(count / 5))))
      .replace('${__P(loops,1)}', stop ? '-1' : mode === 'volume' ? '10' : '1')
      .replace('${__P(duration,0)}', String(stop - delay))
      .replace('${__P(delay,0)}', String(delay))
      .replace('name="ThreadGroup.scheduler">false', 'name="ThreadGroup.scheduler">' + Boolean(stop))
    offset += count
    return xml
  })
  return template.slice(0, start) + blocks.join('\n') + template.slice(end)
}

async function metrics(token) {
  const data = {}
  for (const name of ['process.cpu.usage', 'jvm.memory.used', 'hikaricp.connections.active', 'hikaricp.connections.max']) {
    const sample = await request('/actuator/metrics/' + name, token)
    data[name] = sample.measurements[0].value
  }
  return { time: Date.now(), ...data }
}

export async function run(mode, admin, dir, runId) {
  const samples = [await metrics(admin)]
  const polling = setInterval(async () => {
    try {
      samples.push(await metrics(admin))
    } catch (reason) {
      console.error('Actuator', reason.message)
      samples.push({ time: Date.now(), error: reason.message })
    }
  }, 5000)

  try {
    await writeFile(join(dir, runId + '.jmx'), plan(mode))
    const args = ['-Xms128m', '-Xmx512m', '-Duser.language=en', '-Duser.country=US',
      '-jar', join(JMETER_HOME, 'bin', 'ApacheJMeter.jar'), '-n', '-Jjmeterengine.nongui.port=0',
      '-t', runId + '.jmx', '-l', runId + '.jtl', '-j', runId + '.log',
      '-Jrun=' + runId, '-Jport=' + DIMS_HTTPS_PORT, '-Jpause=' + (mode === 'volume' ? 0 : 3000),
      '-Jjmeter.save.saveservice.response_message=false', '-Jjmeter.save.saveservice.assertion_results_failure_message=false',
      '-Jjmeter.save.saveservice.url=false', '-Jjmeter.save.saveservice.autoflush=true']
    const child = spawn('java', args, { cwd: dir, stdio: 'inherit' })
    const [exit] = await once(child, 'exit')
    if (exit !== 0) throw new Error('JMeter завершился с кодом ' + exit)
  } finally {
    clearInterval(polling)
    await writeFile(join(dir, runId + '.json'), JSON.stringify(samples))
  }
  const csv = await readFile(join(dir, runId + '.jtl'), 'utf8')
  const [header, ...rows] = csv.trim().split(/\r?\n/).map(line => line.split(','))
  const results = rows.map(row => Object.fromEntries(header.map((key, index) => [key, row[index]])))
  return { results, samples }
}
