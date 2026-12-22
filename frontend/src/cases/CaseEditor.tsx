import { useState } from 'react'
import { api } from '../api'
import { useDraft } from '../drafts'
import { localInput } from '../format'
import { go, useAction, useLoad } from '../hooks'
import { priorities, roles } from '../model'
import type { CaseDetail, Employee, Priority } from '../model'
import { useSession } from '../session'
import { Choices, Issue, Modal, Search, Wait } from '../ui/common'
import { DraftNotice } from '../ui/fields'
import type { IconName } from '../ui/Icon'

export const categories: Record<string, IconName> = {
  'Убийство': 'bottle', 'Мошенничество': 'key', 'Кража': 'gem',
  'Шантаж': 'mail', 'Угроза': 'feather', 'Исчезновение': 'clock', 'Другое': 'folder',
}

export function CaseEditor({ file, close, reload }: { file?: CaseDetail; close: () => void; reload?: () => void }) {
  const { user, message } = useSession()
  const item = file?.summary
  const assign = !file || user.role === 'DETECTIVE' && item?.responsible.id === user.id
  const staff = useLoad<Employee[]>(assign ? '/cases/staff' : null)
  const [term, search] = useState('')
  const action = useAction()
  const today = localInput().slice(0, 10)
  const draft = useDraft('case.' + (item?.id ?? 'new'), {
    title: item?.title ?? '', priority: item?.priority ?? 'MEDIUM' as Priority,
    openedAt: item?.openedAt.slice(0, 10) ?? today, category: item?.category ?? '',
    description: file?.description ?? '', responsibleUserId: item?.responsible.id ?? user.id,
    memberIds: [] as number[], version: file?.version,
  })
  const { data, update } = draft
  const people = assign ? staff.data : file?.members
  const owners = people?.filter(p => p.active && (p.role === 'DETECTIVE' || p.role === 'INSPECTOR'))
  const admitted = new Set([user.id, data.responsibleUserId, ...(file?.members ?? []).map(person => person.id)])
  const members = people?.filter(p => !admitted.has(p.id) &&
    (p.fullName + ' ' + roles[p.role]).toLowerCase().includes(term.toLowerCase().trim()))
  const stale = file && data.version !== file.version

  async function save() {
    const memberIds = data.memberIds.filter(id => !admitted.has(id))
    if (item && !file?.members.some(p => p.id === data.responsibleUserId)) memberIds.push(data.responsibleUserId)
    const result = await api<CaseDetail>(item ? '/cases/' + item.id : '/cases', item ? 'PUT' : 'POST',
      { ...data, memberIds })
    draft.discard()
    message(item ? 'Карточка обновлена' : 'Дело № ' + result.summary.number + ' зарегистрировано')
    close()
    if (item) reload?.()
    else go('/cases/' + result.summary.id)
  }

  return <Modal title={item ? 'Изменить дело' : 'Новое дело'} close={close} locked={action.busy} wide>
    <form onSubmit={event => { event.preventDefault(); action.run(save) }}>
      <fieldset className="dialog-content stack" disabled={action.busy}>
        <DraftNotice draft={draft} />
        {stale && <div className="notice caution">Карточка изменилась. Сверьте данные с последней версией.
          <button type="button" className="link" onClick={draft.discard}>Загрузить с сервера</button>
        </div>}
        <label>Название дела
          <input required value={data.title} maxLength={250} onChange={event => update({ title: event.target.value })} />
        </label>
        <div className="two">
          <label>Дата открытия
            <input required type="date" value={data.openedAt} max={today}
              onChange={event => update({ openedAt: event.target.value })} />
          </label>
          <label>Приоритет
            <select value={data.priority} onChange={event => update({ priority: event.target.value as Priority })}>
              <Choices options={priorities} />
            </select>
          </label>
          <label>Категория
            <input list="categories" maxLength={80} value={data.category} placeholder="Другое"
              onChange={event => update({ category: event.target.value })} />
            <datalist id="categories">{Object.keys(categories).map(name => <option key={name}>{name}</option>)}</datalist>
          </label>
          <label>Ответственный
            <select required value={data.responsibleUserId} onChange={event => update({ responsibleUserId: Number(event.target.value) })}>
              <option value="">Выберите сотрудника</option>
              {owners?.map(person => <option key={person.id} value={person.id}>{person.fullName}</option>)}
            </select>
          </label>
        </div>
        <label>Описание происшествия
          <textarea required value={data.description} rows={4} maxLength={20000}
            onChange={event => update({ description: event.target.value })} />
        </label>
        {assign && (!people ? <Wait state={staff} /> : <details className="membership">
          <summary>Открыть доступ сотрудникам{data.memberIds.length > 0 && ' (' + data.memberIds.length + ')'}</summary>
          {people.length > 10 && <Search label="Имя или роль" value={term} onChange={search} />}
          <div className="checks">
            {members?.map(person => <label key={person.id} className="check">
              <input type="checkbox" checked={data.memberIds.includes(person.id)} onChange={event => update({
                memberIds: event.target.checked ? [...data.memberIds, person.id] : data.memberIds.filter(id => id !== person.id),
              })} />
              {person.fullName}<small>{roles[person.role]}</small>
            </label>)}
            {!members?.length && <small>{term ? 'Нет совпадений' : 'Все сотрудники уже имеют доступ.'}</small>}
          </div>
        </details>)}
        <Issue error={action.error} retry={action.issue?.status === 409 ? reload : undefined} />
      </fieldset>
      <div className="dialog-actions">
        <button type="button" disabled={action.busy} onClick={close}>Отмена</button>
        <button className="primary" disabled={action.busy || !people || stale}>
          {action.busy ? 'Сохранение…' : item ? 'Сохранить' : 'Создать дело'}
        </button>
      </div>
    </form>
  </Modal>
}
