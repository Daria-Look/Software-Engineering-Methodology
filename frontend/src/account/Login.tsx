import { useState } from 'react'
import { api, setToken } from '../api'
import { useAction, useTitle } from '../hooks'
import type { Account, Token } from '../model'
import { Brand, Issue } from '../ui/common'
import { Password } from '../ui/fields'
import { Icon } from '../ui/Icon'

export function Login({ start, notice }: { start: (user: Account) => void; notice: string }) {
  useTitle('Вход')
  const action = useAction()
  const [login, setLogin] = useState('')
  const [password, setPassword] = useState('')

  async function submit() {
    const session = await api<Token>('/auth/login', 'POST', { login, password })
    setToken(session.token)
    start(session.user)
  }

  return <main className="entrance">
    <div className="login">
      <div className="login-header"><Brand /></div>
      <form className="stack" onSubmit={event => { event.preventDefault(); action.run(submit) }}>
        <h1>Вход в систему</h1>
        {notice && !action.error && <div role="status" className="notice">{notice}</div>}
        <label>Логин
          <input required name="login" autoComplete="username" value={login} maxLength={120} autoCapitalize="none"
            spellCheck={false} onChange={event => setLogin(event.target.value)} />
        </label>
        <div className="field">
          <label htmlFor="password">Пароль</label>
          <Password id="password" name="password" value={password} autoComplete="current-password"
            onChange={event => setPassword(event.target.value)} />
        </div>
        <Issue error={action.error} />
        <button className="primary" type="submit" disabled={action.busy}>
          {action.busy ? 'Проверяем данные…' : 'Войти'}<Icon name="right" size={17} />
        </button>
      </form>
    </div>
    <div aria-hidden="true" className="panorama" />
  </main>
}
