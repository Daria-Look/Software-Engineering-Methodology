import { useEffect, useState } from 'react'
import { api, token } from '../api'
import { useAction } from '../hooks'

export function Network() {
  const [lost, setLost] = useState(!navigator.onLine)
  const [alert, setAlert] = useState(false)
  const check = useAction()

  useEffect(() => {
    function changed(event: Event) {
      setLost(!(event as CustomEvent<boolean>).detail)
    }
    function offline() { setLost(true) }
    function online() {
      if (!token()) setLost(false)
      else api('/auth/me').catch(offline)
    }
    window.addEventListener('casebook:network', changed)
    window.addEventListener('offline', offline)
    window.addEventListener('online', online)
    return () => {
      window.removeEventListener('casebook:network', changed)
      window.removeEventListener('offline', offline)
      window.removeEventListener('online', online)
    }
  }, [])

  useEffect(() => {
    if (!lost) {
      setAlert(false)
      return
    }
    const timer = window.setTimeout(() => setAlert(true), 5000)
    return () => clearTimeout(timer)
  }, [lost])

  if (!lost) return null
  return <div className="network" role="alert">
    {alert ? 'Нестабильность сети, проверьте подключение к интернету' : 'Связь с сервером потеряна'}
    <button className="link" disabled={check.busy} onClick={() => check.run(async () => {
      if (token()) await api('/auth/me')
      else if (navigator.onLine) setLost(false)
    })}>{check.busy ? 'Проверяем…' : 'Повторить подключение'}</button>
  </div>
}
