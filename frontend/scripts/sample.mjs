import { randomUUID } from 'node:crypto'

const origin = new URL(process.env.DIMS_API_URL ?? 'http://127.0.0.1:8080')
if (!['127.0.0.1', 'localhost', '[::1]'].includes(origin.hostname)) {
  throw new Error('Примеры можно загрузить только в локальный сервер')
}
const password = process.env.DIMS_SAMPLE_PASSWORD
if (!password || password.length < 12 || Buffer.byteLength(password) > 72 || !process.env.DIMS_ADMIN_PASSWORD) {
  throw new Error('Нужны DIMS_ADMIN_PASSWORD и DIMS_SAMPLE_PASSWORD (от 12 символов до 72 байт)')
}

async function api(url, token, body, method = body ? 'POST' : 'GET') {
  const headers = { 'Content-Type': 'application/json' }
  if (token) headers.Authorization = 'Bearer ' + token
  const response = await fetch(new URL('/api' + url, origin), {
    method, headers, body: JSON.stringify(body), redirect: 'error',
  })
  if (!response.ok) throw new Error(url + ' — ' + (await response.text()))
  if (response.status !== 204) return response.json()
}

const staff = [
  ['holmes', 'Шерлок Холмс', 'DETECTIVE'],
  ['watson', 'Джон Ватсон', 'ASSISTANT'],
  ['lestrade', 'Грегори Лестрейд', 'INSPECTOR'],
  ['wiggins', 'Уиггинс', 'AGENT'],
  ['stafford', 'Джон Стаффорд', 'LAB_ANALYST'],
]

const investigations = [
  ['Этюд в багровых тонах', 'Убийство', 'HIGH', 'IN_PROGRESS', '1891-12-21', 'Лористон-гарденс',
    'В пустующем доме на Лористон-гарденс найдено тело Еноха Дреббера. На стене кровью выведено слово RACHE.',
    'Джефферсон Хоуп', 'Надпись «RACHE»', 'Обручальное кольцо', 'Серый пепел'],
  ['Союз рыжих', 'Мошенничество', 'MEDIUM', 'IN_PROGRESS', '1891-12-20', 'Сакс-Кобург-сквер',
    'Джейбез Уилсон сообщил о внезапном роспуске Союза рыжих. Требуется выяснить, зачем его ежедневно выманивали из лавки.',
    'Джейбез Уилсон', 'Газетное объявление', 'Ключ от подвала', 'Следы глины'],
  ['Голубой карбункул', 'Кража', 'HIGH', 'NEW', '1891-12-19', 'Ковент-Гарден',
    'Похищенный драгоценный камень обнаружен в рождественском гусе.',
    'Генри Бейкер', 'Голубой камень', 'Чёрная шляпа', 'Бирка'],
  ['Скандал в Богемии', 'Шантаж', 'MEDIUM', 'IN_PROGRESS', '1891-12-17', 'Брайони-Лодж',
    'Клиент просит установить местонахождение фотографии.',
    'Ирэн Адлер', 'Письмо клиента', 'Фотография', 'Конверт'],
  ['Пять апельсиновых зёрнышек', 'Угроза', 'HIGH', 'NEW', '1891-12-15', 'Хоршем',
    'Джон Опеншоу получил письмо с пятью апельсиновыми зёрнышками.',
    'Джон Опеншоу', 'Зёрнышки', 'Письмо', 'Лист дневника'],
  ['Знак четырёх', 'Исчезновение', 'LOW', 'CLOSED', '1891-12-12', 'Пондишери-Лодж',
    'Установлены обстоятельства исчезновения капитана Морстена.',
    'Мэри Морстен', 'Карманные часы', 'Карта', 'Жемчужина'],
]

const tokens = []
async function signIn(login, password) {
  const { token } = await api('/auth/login', null, { login, password })
  tokens.push(token)
  return token
}

async function sample() {
  const admin = await signIn('admin', process.env.DIMS_ADMIN_PASSWORD)
  if ((await api('/admin/users', admin)).total !== 1 || (await api('/admin/cases', admin)).length) {
    throw new Error('Для примеров нужна новая база с одной учётной записью администратора')
  }
  const ids = {}
  for (const [login, fullName, role] of staff) {
    const { user } = await api('/admin/users', admin, { login, password, fullName, role, caseIds: [] })
    ids[login] = user.id
  }
  const detective = await signIn('holmes', password)
  await api('/auth/me', detective, {
    fullName: staff[0][1], login: 'holmes', officeAddress: 'Бейкер-стрит, 221Б', jobTitle: 'Частный детектив', version: 0,
  }, 'PUT')
  for (const [title, category, priority, status, openedAt, location, description, fullName, ...objects] of investigations) {
    const owner = ['Шантаж', 'Исчезновение'].includes(category) ? ids.lestrade : ids.holmes
    const { summary, version } = await api('/cases', detective, {
      title, category, priority, openedAt, description, responsibleUserId: owner, memberIds: Object.values(ids),
    })
    const path = '/cases/' + summary.id
    const person = await api(path + '/materials/people', detective, {
      fullName, roleInCase: category === 'Убийство' ? 'Подозреваемый' : 'Участник',
    })
    const scene = await api(path + '/materials/scenes', detective, {
      address: location, description, observedAt: openedAt + 'T09:00:00Z',
    })
    const evidence = []
    for (const [i, name] of objects.entries()) {
      evidence.push(await api(path + '/evidence', detective, {
        title: name, description: name + '. Место обнаружения — ' + location + '.',
        location, importance: i === 0 ? 'HIGH' : 'MEDIUM', type: name === 'Серый пепел' ? 'CHEMICAL' : 'MATERIAL',
        foundAt: openedAt + 'T1' + i + ':00:00Z', clientRequestId: randomUUID(),
      }))
    }
    if (category === 'Убийство') {
      const deadline = new Date(Date.now() + 2 * 86400000).toISOString()
      await api(path + '/tasks', detective, {
        title: 'Найти кэбмена № 12457', description: 'Проверить стоянку у Паддингтонского вокзала.',
        assigneeId: ids.wiggins, priority: 'HIGH', deadline,
      })
      await api(path + '/tasks', detective, {
        title: 'Сверить показания', description: 'Уточнить время прибытия кэба на Лористон-гарденс.',
        assigneeId: ids.watson, priority: 'MEDIUM', deadline,
      })
      await api(path + '/labs', detective, {
        evidenceId: evidence[2].id, analysisType: 'Химический анализ табачного пепла',
        questions: 'Можно ли определить сорт табака?', deadline,
      })
      const graph = await api(path + '/graph', detective)
      const locationRef = { type: 'LOCATION', id: scene.id }
      const edges = evidence.map((item) => ({
        source: { type: 'EVIDENCE', id: item.id }, target: locationRef,
        relationshipType: 'Обнаружено по адресу', confidence: 1, importance: 'MEDIUM',
      }))
      await api(path + '/graph', detective, { expectedVersion: graph.version, relationships: edges })
      const current = await api(path + '/graph', detective)
      await api(path + '/graph', detective, {
        expectedVersion: current.version,
        relationships: [{
          source: { type: 'PERSON', id: person.id }, target: locationRef, relationshipType: 'Приехал на кэбе',
          factRole: 'SUPPORTS', confidence: 0.7, importance: 'HIGH',
        }],
        hypothesis: {
          title: 'Убийца приехал на кэбе', description: 'Следы колёс у дома совпадают с колеёй на дороге.',
          confidenceLevel: 0.7, facts: [],
        },
      })
    }
    if (status !== 'NEW') await api(path + '/status', detective, { status, version }, 'PUT')
    console.log(summary.number, title)
  }
}

try {
  await sample()
} finally {
  await Promise.allSettled(tokens.map(token => api('/auth/logout', token, undefined, 'POST')))
}
