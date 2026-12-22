import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { api, reconnect, setToken, stream, token } from './api'

const network: boolean[] = []
const fetch = vi.fn<typeof globalThis.fetch>()

beforeEach(() => {
  const events = new EventTarget()
  events.addEventListener('casebook:network', event => network.push((event as CustomEvent<boolean>).detail))
  vi.stubGlobal('window', events)
  vi.stubGlobal('fetch', fetch)
})

afterEach(() => {
  setToken(null)
  network.length = 0
  fetch.mockReset()
  vi.unstubAllGlobals()
})

it('отмена предыдущего запроса при смене страницы не считается потерей связи', async () => {
  const controller = new AbortController()
  controller.abort()
  fetch.mockRejectedValueOnce(controller.signal.reason)
  await expect(api('/cases', 'GET', undefined, controller.signal)).rejects.toMatchObject({ name: 'AbortError' })
  expect(network).toEqual([])
})

it.each([500, 502, 503, 504])('повторяет проверку связи после ответа прокси %i', async status => {
  setToken('current')
  fetch.mockResolvedValueOnce(new Response(null, { status })).mockResolvedValueOnce(Response.json({ id: 10 }))
  await expect(api('/cases')).rejects.toMatchObject({ status, code: 'OFFLINE' })
  await reconnect()
  expect(fetch.mock.calls[1][0]).toBe('/api/auth/me')
  expect(network).toEqual([false, true])
  expect(token()).toBe('current')
})

it('проверяет доступность сервера перед входом', async () => {
  fetch.mockResolvedValueOnce(Response.json({ status: 'DOWN' })).mockResolvedValueOnce(Response.json({ status: 'UP' }))
  await reconnect()
  await reconnect()
  expect(fetch.mock.calls[0][0]).toBe('/actuator/health')
  expect(network).toEqual([false, true])
})

it('сохраняет сообщение приложения об ошибке сервера', async () => {
  const problem = { code: 'INTERNAL', message: 'Не удалось сохранить файл' }
  fetch.mockResolvedValueOnce(Response.json(problem, { status: 500 }))
  await expect(api('/cases')).rejects.toMatchObject(problem)
  expect(network).toEqual([true])
})

it('отказ справочника не прерывает работу с заключением', async () => {
  const problem = { code: 'CATALOG_UNAVAILABLE', message: 'Справочник веществ недоступен' }
  fetch.mockResolvedValueOnce(Response.json(problem, { status: 502 }))
  await expect(api('/labs/substances')).rejects.toMatchObject(problem)
  expect(network).toEqual([true])
})

it('собирает обновление графа из частей потока и отличает его от уведомления', async () => {
  const cases: number[] = []
  window.addEventListener('casebook:graph', event => cases.push((event as CustomEvent<number>).detail))
  const refresh = vi.fn()
  setToken('current')
  const encoded = new TextEncoder()
  const chunks = new ReadableStream({
    start(writer) {
      writer.enqueue(encoded.encode('event:refresh\ndata:1\n\nevent:gra'))
      writer.enqueue(encoded.encode('ph\r\ndata:18\r\n\r\nevent:graph\ndata:text\n\nevent:logout\ndata:1\n\n'))
      writer.close()
    },
  })
  fetch.mockResolvedValueOnce(new Response(chunks))
  await stream(new AbortController().signal, refresh)
  expect(cases).toEqual([18])
  expect(refresh).toHaveBeenCalledOnce()
  expect(token()).toBeNull()
})

it('поздний отказ по старому токену не закрывает новый сеанс', async () => {
  setToken('previous')
  fetch.mockResolvedValueOnce(new Response(null, { status: 401 }))
  const previous = api('/cases')
  setToken('current')
  await expect(previous).rejects.toMatchObject({ status: 401 })
  expect(token()).toBe('current')
})
