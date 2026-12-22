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
    window.addEventListener('casebook:network', changed)
    window.addEventListener('offline', offline)
    window.addEventListener('online', reconnect)
    return () => {
      window.removeEventListener('casebook:network', changed)
      window.removeEventListener('offline', offline)
      window.removeEventListener('online', reconnect)
    }
  }, [])

  function reconnect() {
    if (!token()) setLost(!navigator.onLine)
    else check.run(async () => { await api('/auth/me') })
  }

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
    <button className="link" disabled={check.busy} onClick={reconnect}>
      {check.busy ? 'Проверяем…' : 'Повторить подключение'}
    </button>
  </div>
}
