import { useState } from 'react'
import { api } from '../api'
import { useDraft } from '../drafts'
import { useAction } from '../hooks'
import { roles } from '../model'
import type { CaseOption, Role, UserDetails } from '../model'
import { useSession } from '../session'
import { Choices, Issue, Modal, Search } from '../ui/common'
import { CancelEdit, DraftNotice, FormBody, Password } from '../ui/fields'

export function AccountEditor({ account, cases, close, saved }: {
  account?: UserDetails; cases: CaseOption[]; close: () => void; saved: (next: UserDetails) => void
}) {
  const { message } = useSession()
  const action = useAction()
  const [password, setPassword] = useState('')
  const [q, search] = useState('')
  const target = account?.user
  const draft = useDraft('user.' + (target?.id ?? 'new'), {
    fullName: target?.fullName ?? '', login: target?.login ?? '', role: target?.role ?? '' as Role | '',
    caseIds: account?.caseIds ?? [], version: target?.version,
  })
  const { data, update } = draft
  const filtered = cases.filter(item => (item.number + ' ' + item.title).toLowerCase().includes(q.trim().toLowerCase()))
  const stale = target && data.version !== target.version

  async function submit() {
    const access = { role: data.role, caseIds: data.role === 'ADMIN' ? [] : data.caseIds }
    if (!target && new TextEncoder().encode(password).length > 72) {
      throw new Error('Пароль должен занимать не более 72 байт. Сократите его или используйте латинские буквы.')
    }
    const result = target ? await api<UserDetails>('/admin/users/' + target.id + '/access', 'PUT', {
      ...access, version: data.version,
    }) : await api<UserDetails>('/admin/users', 'POST', { ...access, login: data.login, fullName: data.fullName, password })
    draft.discard()
    setPassword('')
    message(target ? 'Права доступа изменены' : 'Пользователь добавлен')
    saved(result)
  }

  return <Modal title={target ? 'Изменить права доступа' : 'Новый пользователь'} close={close} locked={action.busy} wide>
    <form onSubmit={event => { event.preventDefault(); action.run(submit) }}>
      <FormBody busy={action.busy}>
        <DraftNotice draft={draft} />
        {stale && <div className="notice caution">Права пользователя изменились. Сбросьте черновик и проверьте список дел.</div>}
        {target ? <div className="identity"><strong>{target.fullName}</strong> ({target.login})</div> : <>
          <label>Имя и фамилия
            <input required maxLength={250} value={data.fullName} onChange={event => update({ fullName: event.target.value })} />
          </label>
          <div className="two">
            <label>Логин
              <input required minLength={3} maxLength={120} pattern="[a-zA-Z0-9._\-]+" autoComplete="off"
                spellCheck={false} autoCapitalize="none" value={data.login} onChange={event => update({ login: event.target.value })} />
              <small>Латинские буквы, цифры, дефис, точка или подчёркивание.</small>
            </label>
            <div className="field">
              <label htmlFor="new-password">Пароль</label>
              <Password id="new-password" autoComplete="new-password" minLength={12} value={password}
                onChange={event => setPassword(event.target.value)} />
              <small>От 12 символов, до 72 байт. В черновике не сохраняется.</small>
            </div>
          </div>
        </>}
        <label>Роль
          <select required value={data.role} onChange={event => update({ role: event.target.value as Role })}>
            <option value="">Выберите роль</option><Choices options={roles} />
          </select>
        </label>
        {target && data.role !== target.role && <div className="notice caution">
          При смене роли пользователю придётся войти заново.
        </div>}
        {data.role === 'ADMIN' ? <div className="notice">Администратор управляет учётными записями. Доступ к материалам дел будет закрыт.</div> :
          <fieldset>
            <legend>Доступ к делам ({data.caseIds.length})</legend>
            {!!cases.length && <Search label="Название или номер дела" value={q} onChange={search} />}
            <div className="checks">
              {filtered.map(item => <label key={item.id} className="check">
                <input type="checkbox" checked={data.caseIds.includes(item.id)} onChange={event => update({
                  caseIds: event.target.checked ? [...data.caseIds, item.id] : data.caseIds.filter(id => id !== item.id),
                })} />
                {item.title}<small className="number">№ {item.number}</small>
              </label>)}
              {!filtered.length && <small>{q ? 'Нет совпадений' : 'Дел пока нет.'}</small>}
            </div>
          </fieldset>}
        <Issue error={action.error} />
      </FormBody>
      <div className="dialog-actions">
        <CancelEdit busy={action.busy} discard={draft.discard} close={close} />
        <button className="primary" disabled={action.busy || stale}>
          {action.busy ? 'Сохранение…' : target ? 'Сохранить права' : 'Добавить пользователя'}
        </button>
      </div>
    </form>
  </Modal>
}
