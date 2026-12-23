import { useState } from 'react'
import { api } from '../api'
import { clearDrafts, hasDrafts, useDraft } from '../drafts'
import { useAction } from '../hooks'
import { roles } from '../model'
import type { Account } from '../model'
import { useSession } from '../session'
import { Avatar, Issue, Modal } from '../ui/common'
import { DraftNotice } from '../ui/fields'
import { Icon } from '../ui/Icon'

export function Profile({ close }: { close: () => void }) {
  const { user, message, setUser, signOut } = useSession()
  const [leaving, setLeaving] = useState(false)
  const [keep, setKeep] = useState(true)
  const action = useAction()
  const draft = useDraft('profile', {
    fullName: user.fullName, login: user.login, jobTitle: user.jobTitle ?? '',
    officeAddress: user.officeAddress ?? '', version: user.version,
  })
  const { data, update } = draft
  const stale = user.version !== data.version

  async function save() {
    const updated = await api<Account>('/auth/me', 'PUT', data)
    setUser(updated)
    draft.discard()
    message('Профиль обновлён')
    close()
  }

  function exit() {
    if (!keep) clearDrafts(user.id)
    signOut()
  }

  if (leaving) return <Modal title="Выйти из системы?" close={() => setLeaving(false)}>
    <div className="dialog-content stack">
      <label className="check"><input type="checkbox" checked={keep} onChange={event => setKeep(event.target.checked)} />
        Оставить черновики в этой вкладке</label>
      <p>Они откроются при следующем входе под вашим логином. После перезагрузки страницы файлы придётся выбрать заново.</p>
    </div>
    <div className="dialog-actions">
      <button onClick={() => setLeaving(false)}>Отмена</button>
      <button className="primary" onClick={exit}>Выйти</button>
    </div>
  </Modal>

  return <Modal title="Мой профиль" close={close} locked={action.busy}>
    <form onSubmit={event => { event.preventDefault(); action.run(save) }}>
      <div className="dialog-content stack">
        <div className="identity"><Avatar name={user.fullName} />{roles[user.role]}</div>
        {stale ? <div className="notice caution stack" role="alert">
          <strong>Учётная запись изменилась. Сверьте данные перед сохранением.</strong>
          <div>{user.fullName} ({user.login})</div>
          {user.jobTitle && <div>{user.jobTitle}</div>}
          {user.officeAddress && <div>{user.officeAddress}</div>}
          <div className="actions">
            <button type="button" onClick={draft.discard}>Загрузить профиль</button>
            <button type="button" onClick={() => update({ version: user.version })}>Оставить мои правки</button>
          </div>
        </div> : <DraftNotice draft={draft} />}
        <label>Имя и фамилия
          <input required maxLength={250} autoComplete="name" value={data.fullName}
            onChange={event => update({ fullName: event.target.value })} />
        </label>
        <label>Логин
          <input required minLength={3} maxLength={120} pattern="[a-zA-Z0-9._\-]+" autoComplete="username"
            value={data.login} onChange={event => update({ login: event.target.value })} />
          <small>Латинские буквы, цифры, дефис, точка или подчёркивание.</small>
        </label>
        <label>Должность
          <input maxLength={120} value={data.jobTitle} onChange={event => update({ jobTitle: event.target.value })} />
        </label>
        <label>Адрес офиса
          <input maxLength={300} value={data.officeAddress} onChange={event => update({ officeAddress: event.target.value })} />
        </label>
        <Issue error={action.error} retry={action.issue?.code === 'STALE' ? () =>
          action.run(async () => setUser(await api<Account>('/auth/me'))) : undefined} />
      </div>
      <div className="dialog-actions">
        <button type="button" className="link push-left" disabled={action.busy}
          onClick={() => hasDrafts(user.id) ? setLeaving(true) : exit()}><Icon name="exit" />Выйти</button>
        <button className="primary" disabled={action.busy || stale}>{action.busy ? 'Сохранение…' : 'Сохранить'}</button>
      </div>
    </form>
  </Modal>
}
