import { api } from '../api'
import { useDraft } from '../drafts'
import { localInput, localInstant } from '../format'
import { go, useAction } from '../hooks'
import { priorities, roles } from '../model'
import type { CaseDetail, Priority, Task } from '../model'
import { useSession } from '../session'
import { Choices, Issue, Modal } from '../ui/common'
import { DraftNotice } from '../ui/fields'

export function Assignees({ file, except }: { file: CaseDetail; except?: number }) {
  return file.members.filter(m => m.active && m.id !== except && ['AGENT', 'ASSISTANT'].includes(m.role))
    .map(person => <option key={person.id} value={person.id}>{person.fullName} · {roles[person.role]}</option>)
}

export function TaskCreator({ file, close }: { file: CaseDetail; close: () => void }) {
  const { message } = useSession()
  const { id, number, title } = file.summary
  const path = '/cases/' + id + '/tasks'
  const action = useAction()
  const draft = useDraft(path, {
    title: '', description: '', priority: 'MEDIUM' as Priority, assigneeId: '', deadline: '',
  })
  const { data, update } = draft
  const available = file.members.some(p => p.active && (p.role === 'AGENT' || p.role === 'ASSISTANT'))

  async function submit() {
    const result = await api<Task>(path, 'POST', {
      ...data, deadline: localInstant(data.deadline), assigneeId: Number(data.assigneeId),
    })
    draft.discard()
    message('Задача ' + result.number + ' назначена')
    go(path + '/' + result.id)
  }

  return <Modal title="Назначить задачу" close={close} locked={action.busy} wide>
    <form onSubmit={event => { event.preventDefault(); action.run(submit) }}>
      <fieldset className="dialog-content stack" disabled={action.busy}>
        <div className="muted">Дело № {number} · {title}</div>
        <DraftNotice draft={draft} />
        <label>Название задачи
          <input required value={data.title} maxLength={250} onChange={event => update({ title: event.target.value })} />
        </label>
        <label>Поручение
          <textarea required rows={5} value={data.description} maxLength={12000}
            onChange={event => update({ description: event.target.value })} />
        </label>
        <label>Исполнитель
          <select required value={data.assigneeId} onChange={event => update({ assigneeId: event.target.value })}>
            <option value="">Выберите сотрудника</option>
            <Assignees file={file} />
          </select>
        </label>
        {!available && <div className="notice caution">Для назначения задачи откройте доступ агенту или ассистенту.
          <a className="button" href={'#/cases/' + id}>К делу</a></div>}
        <div className="two">
          <label>Срок выполнения
            <input required type="datetime-local" value={data.deadline} min={localInput()}
              onChange={event => update({ deadline: event.target.value })} />
          </label>
          <label>Приоритет
            <select value={data.priority} onChange={event => update({ priority: event.target.value as Priority })}>
              <Choices options={priorities} />
            </select>
          </label>
        </div>
        <Issue error={action.error} />
      </fieldset>
      <div className="dialog-actions">
        <button type="button" disabled={action.busy} onClick={close}>Отмена</button>
        <button className="primary" disabled={!available || action.busy}>{action.busy ? 'Назначение…' : 'Назначить'}</button>
      </div>
    </form>
  </Modal>
}
