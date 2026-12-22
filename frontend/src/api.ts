const key = 'casebook.session'
let bearer = readToken()

function readToken() {
  try {
    return sessionStorage.getItem(key)
  } catch {
    return null
  }
}

export function token() {
  return bearer
}

export function setToken(value: string | null) {
  bearer = value
  try {
    if (value) sessionStorage.setItem(key, value)
    else sessionStorage.removeItem(key)
  } catch {
    // В приватном режиме сеанс может жить только до перезагрузки вкладки.
  }
}

export class ApiError extends Error {
  constructor(message: string, readonly status: number, readonly code: string, readonly details: Record<string, unknown> = {}) {
    super(message)
  }
}

function connected(online: boolean) {
  window.dispatchEvent(new CustomEvent('casebook:network', { detail: online }))
}

function offline(status = 0) {
  connected(false)
  return new ApiError('Нет ответа от сервера. Проверьте подключение и повторите попытку.', status, 'OFFLINE')
}

function failed(status: number, data: unknown, usedToken: string | null) {
  const body = data as { code?: string; message?: string; details?: Record<string, unknown> } | null
  if ([500, 502, 503, 504].includes(status) && !body?.code) return offline(status)
  connected(true)
  if (status === 401 && usedToken && usedToken === bearer) {
    setToken(null)
    window.dispatchEvent(new Event('casebook:expired'))
  }
  const fallback: Record<number, string> = {
    400: 'Проверьте введённые данные',
    401: 'Сеанс завершён. Войдите снова.',
    403: 'Недостаточно прав для этого действия',
    404: 'Запись не найдена или доступ к ней закрыт',
    409: 'Запись изменилась. Обновите данные.',
    413: 'Превышен допустимый размер файла',
  }
  const message = body?.code && body?.message || fallback[status] || 'Сервер не смог выполнить запрос. Повторите попытку позже.'
  return new ApiError(message, status, body?.code || 'HTTP', body?.details)
}

async function request(path: string, options: RequestInit = {}) {
  const usedToken = bearer
  const headers = new Headers(options.headers)
  if (usedToken) headers.set('Authorization', 'Bearer ' + usedToken)
  if (options.body) headers.set('Content-Type', 'application/json')
  let response: Response
  try {
    response = await fetch('/api' + path, { ...options, headers, cache: 'no-store', redirect: 'error' })
  } catch (error) {
    if (options.signal?.aborted) throw error
    throw offline()
  }
  if (!response.ok) throw failed(response.status, await response.json().catch(() => null), usedToken)
  connected(true)
  return response
}

export async function reconnect() {
  if (bearer) {
    await api('/auth/me')
    return
  }
  const response = await fetch('/actuator/health', { cache: 'no-store', redirect: 'error', signal: AbortSignal.timeout(5000) })
  connected(response.ok && (await response.json()).status === 'UP')
}

export async function api<T>(path: string, method = 'GET', body?: unknown, signal?: AbortSignal): Promise<T> {
  const timeout = AbortSignal.timeout(45000)
  const response = await request(path, {
    method,
    body: body == null ? undefined : JSON.stringify(body),
    signal: signal ? AbortSignal.any([signal, timeout]) : timeout,
  }).catch(error => {
    if (timeout.aborted) throw offline()
    throw error
  })
  if (response.status === 204) return undefined as T
  return response.json()
}

export function upload<T>(path: string, method: 'PUT' | 'POST', body: unknown, files: File[],
                          progress: (percent: number) => void): Promise<T> {
  if (!files.length) return api(path, method, body)
  const data = new FormData()
  data.append('request', new Blob([JSON.stringify(body)], { type: 'application/json' }))
  for (const file of files) data.append('files', file)
  return new Promise<T>((resolve, reject) => {
    const xhr = new XMLHttpRequest()
    const usedToken = bearer
    xhr.open(method, '/api' + path)
    if (usedToken) xhr.setRequestHeader('Authorization', 'Bearer ' + usedToken)
    xhr.timeout = 180000
    xhr.responseType = 'json'
    xhr.upload.onprogress = event => {
      if (event.lengthComputable) progress(Math.round(event.loaded * 100 / event.total))
    }
    xhr.onload = () => {
      if (xhr.status < 200 || xhr.status >= 300) return reject(failed(xhr.status, xhr.response, usedToken))
      connected(true)
      resolve(xhr.response)
    }
    xhr.onabort = xhr.onerror = xhr.ontimeout = () => reject(offline())
    xhr.send(data)
  })
}

export async function fetchFile(path: string) {
  const response = await request(path, { signal: AbortSignal.timeout(90000) })
  return response.blob()
}

export async function download(path: string, name: string) {
  const url = URL.createObjectURL(await fetchFile(path))
  const link = document.createElement('a')
  link.download = name
  link.href = url
  link.click()
  window.setTimeout(() => URL.revokeObjectURL(url), 30000)
}

export async function stream(signal: AbortSignal, refresh: () => void) {
  const session = bearer
  let delay = 1000
  let reconnecting = false
  while (!signal.aborted && session && session === bearer) {
    try {
      const response = await request('/notifications/stream', { headers: { Accept: 'text/event-stream' }, signal })
      if (!response.body || signal.aborted || session !== bearer) return
      if (reconnecting) window.dispatchEvent(new CustomEvent('casebook:graph'))
      const reader = response.body.pipeThrough(new TextDecoderStream()).getReader()
      delay = 1000
      let buffer = ''
      for (;;) {
        const { value, done } = await reader.read()
        if (done || signal.aborted || session !== bearer) break
        const parts = (buffer + value).split(/\r?\n\r?\n/)
        buffer = parts.pop() ?? ''
        for (const event of parts) {
          if (/^event:\s*refresh$/m.test(event)) refresh()
          if (/^event:\s*graph$/m.test(event)) {
            const id = /^data:\s*(\d+)$/m.exec(event)
            if (id) window.dispatchEvent(new CustomEvent('casebook:graph', { detail: Number(id[1]) }))
          }
          if (/^event:\s*logout$/m.test(event)) {
            if (bearer) {
              setToken(null)
              window.dispatchEvent(new Event('casebook:expired'))
            }
            return
          }
        }
      }
    } catch (error) {
      if (signal.aborted || error instanceof ApiError && error.status === 401) return
    }
    reconnecting = true
    if (!signal.aborted) await new Promise(resolve => setTimeout(resolve, delay))
    delay = Math.min(delay * 2, 30000)
  }
}
