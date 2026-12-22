import { describe, expect, it } from 'vitest'
import { byteSize, caseDate, coordinatesText, home, initials, localInput, localInstant, parseCoordinates, plural, query } from './format'

describe('Координаты', () => {
  it('сохраняет нулевые значения и знак долготы', () => {
    expect(parseCoordinates(' 0, -180 ')).toEqual({ latitude: 0, longitude: -180 })
    expect(parseCoordinates('51.501 -0.126')).toEqual({ latitude: 51.501, longitude: -0.126 })
    expect(parseCoordinates(coordinatesText({ latitude: -90, longitude: 12.345678 }))).toEqual({ latitude: -90, longitude: 12.345678 })
    expect(parseCoordinates('')).toBeNull()
  })
  it.each(['1', '00,', '91, 33', '0,180.1', 'NaN,12', '1.1234567, 0', '1,2,3'])('отклоняет %s', invalid => {
    expect(() => parseCoordinates(invalid)).toThrow()
  })
})

it('отличает дату дела от конкретного момента времени', () => {
  expect(caseDate('1891-12-21T00:00:00Z')).toBe('21.12.1891')
  const instant = '2025-11-03T10:27:00.000Z'
  expect(localInstant(localInput(instant))).toBe(instant)
})

it('собирает путь и фильтр с нулевой страницей', () => {
  expect(query('/cases', { page: 0, priority: '', q: 'a & b' })).toBe('/cases?page=0&q=a+%26+b')
  expect(home('ADMIN')).toBe('/users')
  expect(home('AGENT')).toBe('/tasks')
  expect(home('LAB_ANALYST')).toBe('/labs')
})

it('форматирует подписи реестра', () => {
  expect(initials(' Шерлок  Холмс ')).toBe('ШХ')
  expect(plural(21, ['дело', 'дела', 'дел'])).toBe('21 дело')
  expect(plural(12, ['дело', 'дела', 'дел'])).toBe('12 дел')
  expect(byteSize(52428800)).toBe('50 МБ')
})
