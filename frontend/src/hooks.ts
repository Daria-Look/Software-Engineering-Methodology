import { useCallback, useEffect, useRef, useState } from 'react'
import { api, ApiError } from './api'

export function go(path: string) {
  window.location.hash = path
}

export function useRoute() {
  const [route, setRoute] = useState(location.hash.slice(1))
  useEffect(() => {
    function changed() {
      setRoute(location.hash.slice(1))
      window.scrollTo({ top: 0 })
    }
    window.addEventListener('hashchange', changed)
    return () => window.removeEventListener('hashchange', changed)
  }, [])
  return route
}

export function useTitle(title: string) {
  useEffect(() => {
    document.title = title + ' — Casebook Holmes'
  }, [title])
}

export function useDebounced<T>(value: T, ms = 220, initial: T = value) {
  const [current, set] = useState(initial)
  useEffect(() => {
    const timer = setTimeout(() => set(value), ms)
    return () => clearTimeout(timer)
  }, [value, ms])
  return current
}

type LoadState<T> = { path: string; data?: T; error?: Error; loading: boolean }

export function useLoad<T>(path: string | null) {
  const [state, set] = useState<LoadState<T>>({ path: '', loading: !!path })
  const [version, bump] = useState(0)
  const reload = useCallback(() => bump(n => n + 1), [])
  useEffect(() => {
    if (!path) return
    const controller = new AbortController()
    set(previous => ({ path, data: previous.path === path ? previous.data : undefined, loading: true }))
    api<T>(path, 'GET', undefined, controller.signal).then(data => {
      if (!controller.signal.aborted) set({ path, data, loading: false })
    }).catch(error => {
      if (!controller.signal.aborted) set({ path, error, loading: false })
    })
    return () => controller.abort()
  }, [path, version])
  const active = path === state.path
  return { data: active ? state.data : undefined, error: active ? state.error : undefined,
    loading: active ? state.loading : !!path, reload }
}

export function useAction() {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<Error | null>(null)
  const lock = useRef(false)
  const run = useCallback(async (action: () => Promise<void>) => {
    if (lock.current) return
    setBusy(true)
    lock.current = true
    setError(null)
    try {
      await action()
    } catch (error) {
      setError(error instanceof Error ? error : new Error('Не удалось выполнить действие'))
    } finally {
      lock.current = false
      setBusy(false)
    }
  }, [])
  const issue = error instanceof ApiError ? error : undefined
  return { error, issue, busy, run, clear: () => setError(null) }
}
