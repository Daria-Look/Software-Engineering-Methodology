import { createContext, useCallback, useContext, useEffect, useState } from 'react'
import type { ReactNode } from 'react'
import { reconnect } from '../api'
import { useAction } from '../hooks'

const NetworkState = createContext<ReactNode>(null)

export function NetworkProvider({ children }: { children: ReactNode }) {
  const [lost, setLost] = useState(!navigator.onLine)
  const [alert, setAlert] = useState(false)
  const { busy, run } = useAction()
  const retry = useCallback(() => run(reconnect), [run])

  useEffect(() => {
    function changed(event: Event) {
      setLost(!(event as CustomEvent<boolean>).detail)
    }
    function offline() { setLost(true) }
    window.addEventListener('casebook:network', changed)
    window.addEventListener('offline', offline)
    window.addEventListener('online', retry)
    return () => {
      window.removeEventListener('casebook:network', changed)
      window.removeEventListener('offline', offline)
      window.removeEventListener('online', retry)
    }
  }, [retry])

  useEffect(() => {
    if (!lost) {
      setAlert(false)
      return
    }
    const timer = window.setTimeout(() => setAlert(true), 5000)
    return () => clearTimeout(timer)
  }, [lost])

  const notice = lost && <div className="network" role="alert">
    {alert ? 'Нестабильность сети, проверьте подключение к интернету' : 'Связь с сервером потеряна'}
    <button className="link" disabled={busy} onClick={retry}>
      {busy ? 'Проверяем…' : 'Повторить подключение'}
    </button>
  </div>
  return <NetworkState.Provider value={notice}>{children}</NetworkState.Provider>
}

export function Network() {
  return useContext(NetworkState)
}
