import { useEffect, useState } from 'react'
import { Notifications } from './account/Notifications'
import { Profile } from './account/Profile'
import { home, initials } from './format'
import { useRoute } from './hooks'
import { roles } from './model'
import type { Role } from './model'
import { useSession } from './session'
import { Avatar, Brand, IconButton } from './ui/common'
import { Icon } from './ui/Icon'
import type { IconName } from './ui/Icon'
import { Pages } from './Pages'

type Link = [string, string, IconName]

function navigation(role: Role): Link[] {
  const tasks: Link = ['tasks', 'Задачи', 'tasks']
  const labs: Link = ['labs', 'Экспертизы', 'lab']
  if (role === 'AGENT') return [tasks, ['field', 'Мои улики', 'search']]
  if (role === 'LAB_ANALYST') return [labs]
  if (role === 'ADMIN') return [['users', 'Пользователи', 'users'], ['audit', 'Журнал', 'document']]
  return [['cases', 'Дела', 'folder'], tasks, labs]
}

export function initialTheme() {
  const system = window.matchMedia('(prefers-color-scheme: dark)').matches
  try {
    const saved = localStorage.getItem('casebook.theme')
    return saved ? saved === 'dark' : system
  } catch {
    return system
  }
}

export function Workspace() {
  const { user } = useSession()
  const route = useRoute() || home(user.role)
  const [profile, showProfile] = useState(false)
  const [dark, setDark] = useState(initialTheme)
  const links = navigation(user.role)
  useEffect(() => {
    const theme = dark ? 'dark' : 'light'
    document.documentElement.dataset.theme = theme
    try {
      localStorage.setItem('casebook.theme', theme)
    } catch {
      return
    }
  }, [dark])

  return <>
    <a className="skip" href="#content" onClick={event => {
      event.preventDefault()
      document.getElementById('content')?.focus()
    }}>Перейти к содержимому</a>
    <header className={user.role === 'AGENT' ? 'mast field-mast' : 'mast'}>
      <div className="wrap">
        <Brand href={home(user.role)} />
        <nav className="sections" aria-label="Разделы">
          {links.map(([name, text, icon]) => <a key={name} href={'#/' + name}
            aria-current={route.split('/')[1] === name ? 'page' : undefined}>
            <Icon name={icon} />{text}
          </a>)}
          {user.role === 'AGENT' && <button className="dock-profile" onClick={() => showProfile(true)}>
            <Icon name="user" />Профиль
          </button>}
        </nav>
        <div className="tools">
          <IconButton icon={dark ? 'sun' : 'moon'} label={dark ? 'Светлая тема' : 'Тёмная тема'} onClick={() => setDark(!dark)} />
          <Notifications />
          <button type="button" className="profile"
            aria-label={initials(user.fullName) + ' ' + roles[user.role] + ', мой профиль, ' + user.fullName}
            onClick={() => showProfile(true)}>
            <Avatar name={user.fullName} /> <span>{roles[user.role]}</span><Icon name="down" size={16} />
          </button>
        </div>
      </div>
    </header>
    <main id="content" tabIndex={-1}><Pages route={route} key={route} /></main>
    {profile && <Profile close={() => showProfile(false)} />}
  </>
}
