import { useState } from 'react'
import { api, upload } from '../api'
import { useDraft } from '../drafts'
import { coordinatesText, dateTime, localInput, localInstant, parseCoordinates } from '../format'
import { useAction, useLoad } from '../hooks'
import { taskStates } from '../model'
import type { CaseDetail, Task } from '../model'
import { useSession } from '../session'
import { Attachments, Issue, Modal, PriorityMark, Status, Wait } from '../ui/common'
import { DraftNotice, FilePicker, LocationInput } from '../ui/fields'
import { Facts } from '../ui/records'
import { availableCommands, commands } from './commands'
import type { Command } from './commands'
import { Assignees } from './TaskCreator'

interface Props { task: Task; close: () => void; reload: () => void; file?: CaseDetail }

const messages: Record<Command, string> = {
  START: 'Задача взята в работу', SUBMIT: 'Результат отправлен на проверку', FAIL: 'Причина невыполнения сохранена',
  REVIEW: 'Проверка начата', ACCEPT: 'Результат принят', REWORK: 'Задача возвращена на доработку',
  REASSIGN: 'Исполнитель изменён', EXTEND_DEADLINE: 'Срок продлён', CANCEL: 'Задача отменена',
}

function resource(task: Task) {
  return '/cases/' + task.caseId + '/tasks/' + task.id
}

function TaskCommand({ task, file, command, close, reload, done }: Props & { command: Command; done: (item: Task) => void }) {
  const members = useLoad<CaseDetail>(command === 'REASSIGN' && !file ? '/cases/' + task.caseId : null)
  const parent = file ?? members.data
  const draft = useDraft('task.' + task.id + '.' + command, {
    text: '', deadline: '', assigneeId: '', coordinates: '', version: task.version,
  })
  const { data, update } = draft
  const [progress, setProgress] = useState<number>()
  const action = useAction()
  const submission = command === 'SUBMIT' || command === 'FAIL'
  const textLabel = {
    SUBMIT: 'Результат работы', FAIL: 'Причина невыполнения', REWORK: 'Что нужно доработать?',
    ACCEPT: 'Комментарий к результату (необязательно)',
  }
  const stale = task.version !== data.version

  async function submit() {
    const body = {
      action: command, version: data.version,
      text: data.text.trim() || undefined, coordinates: parseCoordinates(data.coordinates),
      assigneeId: Number(data.assigneeId) || undefined, deadline: data.deadline ? localInstant(data.deadline) : undefined,
    }
    setProgress(0)
    try {
      const result = await upload<Task>(resource(task) + '/commands', 'POST', body, draft.files, setProgress)
      draft.discard()
      done(result)
    } finally {
      setProgress(undefined)
    }
  }

  return <Modal title={commands[command]} close={close} locked={action.busy} wide={submission}>
    <form onSubmit={event => { event.preventDefault(); action.run(submit) }}>
      <fieldset className="dialog-content stack" disabled={action.busy}>
        <strong>{task.number} · {task.title}</strong>
        <DraftNotice draft={draft} />
        {stale && <div className="notice caution">Статус или условия задачи изменились.
          <button type="button" className="link" onClick={close}>Сверить с задачей</button>
        </div>}
        {command in textLabel && <label>{textLabel[command as keyof typeof textLabel]}
          <textarea maxLength={30000} required={command !== 'ACCEPT'} rows={submission ? 6 : 3}
            value={data.text} onChange={event => update({ text: event.target.value })} />
        </label>}
        {submission && <>
          <LocationInput value={data.coordinates} change={coordinates => update({ coordinates })} />
          <FilePicker draft={draft} progress={progress} />
        </>}
        {command === 'CANCEL' && <p>Исполнитель получит уведомление. Вернуть отменённую задачу в работу нельзя.</p>}
        {command === 'EXTEND_DEADLINE' && <label>Новый срок
          <input type="datetime-local" value={data.deadline} required
            min={localInput(new Date(Math.max(Date.now(), Date.parse(task.deadline)) + 60000).toISOString())}
            onChange={event => update({ deadline: event.target.value })} />
          <small>Текущий срок — {dateTime(task.deadline)}</small>
        </label>}
        {command === 'REASSIGN' && (parent ? <label>Новый исполнитель
          <select required value={data.assigneeId} onChange={event => update({ assigneeId: event.target.value })}>
            <option value="">Выберите сотрудника</option>
            <Assignees file={parent} except={task.assigneeId} />
          </select>
          <small>Сейчас выполняет {task.assigneeName}</small>
        </label> : <Wait state={members} />)}
        <Issue error={action.error} retry={action.issue?.status === 409 ? reload : undefined} />
      </fieldset>
      <div className="dialog-actions">
        <button type="button" disabled={action.busy} onClick={close}>Назад</button>
        <button className="primary" disabled={action.busy || stale || !!draft.missing.length || command === 'REASSIGN' && !parent}>
          {action.busy ? 'Сохранение…' : commands[command]}
        </button>
      </div>
    </form>
  </Modal>
}

export function TaskDetails({ task, file, close, reload }: Props) {
  const { user, message } = useSession()
  const action = useAction()
  const [command, select] = useState<Command>()
  const [updated, setUpdated] = useState<Task>()
  const current = updated && updated.version > task.version ? updated : task
  const options = availableCommands(user, current)
  const path = resource(current)

  function done(item: Task, code: Command) {
    setUpdated(item)
    select(undefined)
    message(messages[code])
    reload()
  }

  function run(code: Command) {
    if (code !== 'START' && code !== 'REVIEW') {
      select(code)
      return
    }
    action.run(async () => {
      done(await api<Task>(path + '/commands', 'POST', { action: code, version: current.version }), code)
    })
  }

  if (command) return <TaskCommand command={command} task={current} file={file} reload={reload}
    done={item => done(item, command)} close={() => select(undefined)} />

  return <Modal title={current.title} close={close} locked={action.busy} wide>
    <div className="dialog-content stack work-details">
      <div className="work-title">
        <span className="mono">{current.number}</span>
        <Status code={current.status}>{taskStates[current.status]}</Status>
        <PriorityMark level={current.priority} />
      </div>
      {user.role === 'AGENT' ? <div className="muted">Дело № {current.caseNumber} · {current.caseTitle}</div> :
        <a className="case-link" href={'#/cases/' + current.caseId}>Дело № {current.caseNumber} · {current.caseTitle}</a>}
      <p className="prose">{current.description}</p>
      <Facts rows={[
        ['Исполнитель', current.assigneeName],
        ['Срок выполнения', dateTime(current.deadline)],
        ['Отправлено', current.submittedAt && dateTime(current.submittedAt)],
        ['Координаты', coordinatesText(current.coordinates)],
      ]} />
      {current.resultText && <section className="detail-block"><h3>Результат</h3><p className="prose">{current.resultText}</p></section>}
      {current.failureReason && <section className="detail-block"><h3>Причина невыполнения</h3>
        <p className="prose">{current.failureReason}</p></section>}
      <Attachments files={current.files} path={id => path + '/files/' + id} />
      {current.reviewComment && <section className="detail-block"><h3>Комментарий проверяющего</h3>
        <p className="prose">{current.reviewComment}</p></section>}
      {current.caseClosed && <div className="notice">Дело закрыто.</div>}
      <Issue error={action.error} retry={reload} />
      <div className="actions">
        {options.map((code, index) => <button key={code} disabled={action.busy} data-command={code} onClick={() => run(code)}
          className={code === 'CANCEL' ? 'danger' : index === 0 ? 'primary' : ''}>{commands[code]}</button>)}
        {user.role === 'AGENT' && !current.caseClosed && current.status !== 'CANCELLED' &&
          <a className="button" href={'#/field/new/' + current.caseId}>Добавить улику</a>}
      </div>
    </div>
  </Modal>
}
