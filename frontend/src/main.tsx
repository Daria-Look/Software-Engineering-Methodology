import { StrictMode, useEffect, useState } from 'react'
import { createRoot } from 'react-dom/client'
import './styles/base.css'
import './styles/app.css'
import { api, setToken, token } from './api'
import { Login } from './account/Login'
import { Network, NetworkProvider } from './account/Network'
import { initialTheme, Workspace } from './Workspace'
import { home } from './format'
import { go, useLoad } from './hooks'
import type { Account } from './model'
import { SessionContext } from './session'
import { Wait } from './ui/common'
import { Icon } from './ui/Icon'

function App() {
  const [user, setUser] = useState<Account>()
  const [notice, setNotice] = useState('')
  const [flash, message] = useState('')
  const session = useLoad<Account>(!user && token() ? '/auth/me' : null)

  useEffect(() => {
    if (session.data && token()) setUser(session.data)
  }, [session.data])
  useEffect(() => {
    function expired() {
      setNotice('Сеанс завершён. Войдите снова.')
      setUser(undefined)
      message('')
    }
    window.addEventListener('casebook:expired', expired)
    return () => window.removeEventListener('casebook:expired', expired)
  }, [])
  useEffect(() => {
    if (!flash) return
    const clear = () => message('')
    const handle = window.setTimeout(clear, 4000)
    window.addEventListener('click', clear, true)
    window.addEventListener('keydown', clear, true)
    return () => {
      clearTimeout(handle)
      window.removeEventListener('click', clear, true)
      window.removeEventListener('keydown', clear, true)
    }
  }, [flash])

  function signOut() {
    api('/auth/logout', 'POST').catch(() => {
      if (!token()) setNotice('Локальный сеанс закрыт. Сервер не подтвердил выход.')
    })
    setToken(null)
    setUser(undefined)
    setNotice('')
    message('')
    go('')
  }

  return <>
    <Network />
    {user ? <SessionContext.Provider value={{ user, setUser, message, signOut, flash }}>
      <Workspace />
      {flash && <div role="status" className="toast"><Icon name="check" />{flash}</div>}
    </SessionContext.Provider> : token() ? <div className="restore stack">
      <Wait state={session} />
      {session.error && <button onClick={signOut}>Выйти</button>}
    </div> : <Login notice={notice} start={account => {
      setUser(account)
      if (!location.hash) go(home(account.role))
    }} />}
  </>
}

document.documentElement.dataset.theme = initialTheme() ? 'dark' : 'light'
createRoot(document.getElementById('root')!).render(
  <StrictMode><NetworkProvider><App /></NetworkProvider></StrictMode>
)
