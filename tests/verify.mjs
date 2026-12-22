import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { randomUUID } from 'node:crypto'
import { realpathSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

const version = process.argv[2] ?? '16'
assert.ok(['14', '16'].includes(version), 'Укажите версию PostgreSQL 14 или 16')
const project = 'casebook-verify-' + randomUUID().slice(-12)
const root = fileURLToPath(new URL('.', import.meta.url))
const endpoint = execFileSync('docker',
  ['context', 'inspect', '--format', '{{.Endpoints.docker.Host}}'], { encoding: 'utf8' }).trim()
for (const host of [endpoint, process.env.DOCKER_HOST].filter(Boolean)) {
  assert.match(host, /^(npipe|unix):/, 'Проверка разрешена только на локальном Docker')
}

const env = { ...process.env, POSTGRES_MAJOR: version, DIMS_TEST_ADMIN_PASSWORD: randomUUID(),
  DIMS_TEST_PASSWORD: randomUUID() }

function compose(args, options = {}) {
  return execFileSync('docker', ['compose', '-p', project, '-f', 'compose.yaml', ...args], {
    cwd: root, env, encoding: 'utf8', stdio: 'inherit', ...options,
  })
}

const server = ['run', '--rm', '--no-deps']
const maven = ['mvn', '--batch-mode', '--no-transfer-progress', 'verify']
if (env.DIMS_TEST_MAVEN_CACHE) {
  server.push('-v', realpathSync(env.DIMS_TEST_MAVEN_CACHE) + ':/cache:ro')
  maven.push('--offline', '-Dmaven.repo.local=/cache')
}

const psql = ['db', 'psql', '-X', '-v', 'ON_ERROR_STOP=1', '-d', 'casebook_test']
const check = ['exec', '-T', ...psql, '-U', 'casebook']
console.log(project, 'PostgreSQL', version)
try {
  compose(['run', '--build', '--rm', '--no-deps', 'client'])
  compose(['up', '-d', '--wait', '--wait-timeout', '120', 'db'])
  compose(['exec', '-T', '-e', 'DIMS_TEST_PASSWORD', ...psql, '-U', 'postgres'], {
    stdio: ['pipe', 'inherit', 'inherit'],
    input: `\\set password \`printenv DIMS_TEST_PASSWORD\`
create role casebook login password :'password';
alter database casebook_test owner to casebook;
`,
  })
  compose([...check, '-f', '/checks/tests/database/integrity.sql'])
  compose([...server, 'server', ...maven])
  const remaining = compose([...check, '-Atc',
    "select count(*) from pg_namespace where nspname like 'casebook_test_%' or nspname like 'dims_integrity_%'",
  ], { stdio: ['ignore', 'pipe', 'inherit'] })
  assert.equal(remaining.trim(), '0', 'После проверок остались тестовые схемы')
} finally {
  compose(['down', '--volumes'])
  try {
    execFileSync('docker', ['image', 'rm', '--no-prune', project + '-client:latest'], { stdio: 'pipe' })
  } catch (error) {
    if (!error.stderr?.toString().includes('No such image')) throw error
  }
}
