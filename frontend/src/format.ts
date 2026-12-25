import type { Coordinates, NodeRef, Role } from './model'

const dates = new Intl.DateTimeFormat('ru-RU', { day: '2-digit', month: '2-digit', year: 'numeric' })
const times = new Intl.DateTimeFormat('ru-RU', { hour: '2-digit', minute: '2-digit' })

export function date(value: string) {
  return dates.format(new Date(value))
}

export function dateTime(value: string) {
  return date(value) + ', ' + times.format(new Date(value))
}

export function caseDate(value: string) {
  return value.slice(0, 10).split('-').reverse().join('.')
}

export function localInput(value = new Date().toISOString()) {
  const instant = new Date(value)
  return new Date(instant.getTime() - instant.getTimezoneOffset() * 60000).toISOString().slice(0, 16)
}

export function localInstant(value: string) {
  if (!value || Number.isNaN(Date.parse(value))) throw new Error('Проверьте дату и время')
  return new Date(value).toISOString()
}

export function coordinatesText(point?: Coordinates | null) {
  return point ? point.latitude + ', ' + point.longitude : ''
}

export function parseCoordinates(raw: string): Coordinates | null {
  const value = raw.trim()
  if (!value) return null
  const match = /^([+-]?\d+(?:\.\d{1,6})?)(?:\s*[,;]\s*|\s+)([+-]?\d+(?:\.\d{1,6})?)$/.exec(value)
  if (!match) throw new Error('Введите широту и долготу через запятую, например 51.5074, -0.1278')
  const latitude = Number(match[1])
  const longitude = Number(match[2])
  if (Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
    throw new Error('Широта должна быть от −90 до 90°, долгота от −180 до 180°')
  }
  return { latitude, longitude }
}

export function byteSize(bytes: number) {
  if (bytes < 1024) return bytes + ' Б'
  const mb = bytes >= 1024 ** 2
  return (bytes / (mb ? 1024 ** 2 : 1024)).toLocaleString('ru-RU', { maximumFractionDigits: 1 }) + (mb ? ' МБ' : ' КБ')
}

export function initials(name: string) {
  return name.trim().split(/\s+/).slice(0, 2).map(part => part[0]).join('').toLocaleUpperCase('ru')
}

export function home(role: Role) {
  if (role === 'AGENT') return '/tasks'
  if (role === 'LAB_ANALYST') return '/labs'
  if (role === 'ADMIN') return '/users'
  return '/cases'
}

export function detailPath(base: string, ref: NodeRef) {
  switch (ref.type) {
    case 'CASE': return base
    case 'EVIDENCE': return base + '/evidence/' + ref.id
    case 'PERSON': return base + '/materials/people/' + ref.id
    case 'INTERVIEW': return base + '/materials/interviews/' + ref.id
    case 'LOCATION': return base + '/materials/scenes/' + ref.id
    case 'HYPOTHESIS': return base + '/hypotheses/' + ref.id
    case 'TASK': return base + '/tasks/' + ref.id
    case 'LAB': return base + '/labs/' + ref.id
  }
}

export function query(path: string, params: Record<string, string | number | undefined | null>) {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value !== '' && value != null) search.set(key, String(value))
  }
  return search.size ? path + '?' + search : path
}

export function plural(count: number, [one, few, many]: [string, string, string]) {
  const category = new Intl.PluralRules('ru').select(count)
  return count + ' ' + (category === 'one' ? one : category === 'few' ? few : many)
}
