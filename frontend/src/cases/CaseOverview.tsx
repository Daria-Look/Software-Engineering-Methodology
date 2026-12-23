import { useState } from 'react'
import { api } from '../api'
import { caseDate, dateTime, plural } from '../format'
import { useAction } from '../hooks'
import { caseStates, roles } from '../model'
import type { CaseDetail } from '../model'
import { useSession } from '../session'
import { Avatar, Issue, Modal, PriorityMark, Status } from '../ui/common'
import { Icon } from '../ui/Icon'
import { Stamp } from './Stamp'
import type { StampName } from './Stamp'
import { CaseEditor } from './CaseEditor'

type Props = { file: CaseDetail; reload: () => void }

function ChangeStatus({ file, reload, close }: Props & { close: () => void }) {
  const { message } = useSession()
  const action = useAction()
  const { summary, version } = file
  const path = '/cases/' + summary.id
  const closed = summary.status === 'CLOSED'
  const [confirm, setConfirm] = useState(false)
  const pending = action.issue?.code === 'UNFINISHED_WORK' ? action.issue.details : undefined
  const tasks = Number(pending?.tasks ?? file.openTasks)
  const labs = Number(pending?.labs ?? file.openLabs)

  async function change() {
    await api(path + '/status', 'PUT', {
      version, status: closed ? 'IN_PROGRESS' : 'CLOSED', confirmPending: confirm,
    })
    message(closed ? 'Расследование возобновлено' : 'Дело № ' + summary.number + ' закрыто')
    close()
    reload()
  }

  return <Modal title={closed ? 'Возобновить расследование?' : 'Закрыть дело?'} close={close} locked={action.busy}>
    <div className="dialog-content stack">
      <strong>№ {summary.number} · {summary.title}</strong>
      {closed ? <p>Участники снова смогут редактировать материалы и выполнять задачи.</p> :
        <p>Материалы дела останутся доступны для чтения. Чтобы внести изменения, придётся возобновить расследование.</p>}
      {!closed && tasks + labs > 0 && <>
        <div className="notice caution stack">Остались незавершённые работы.
          <div className="actions">
            {tasks > 0 && <a className="button" href={'#' + path + '/tasks'}>{plural(tasks, ['задача', 'задачи', 'задач'])}</a>}
            {labs > 0 && <a className="button" href={'#' + path + '/labs'}>{plural(labs, ['экспертиза', 'экспертизы', 'экспертиз'])}</a>}
          </div>
        </div>
        <label className="check"><input type="checkbox" checked={confirm} onChange={event => setConfirm(event.target.checked)} />
          Закрыть дело с незавершёнными работами</label>
      </>}
      {!pending && <Issue error={action.error} />}
    </div>
    <div className="dialog-actions">
      <button onClick={close} disabled={action.busy}>Отмена</button>
      <button className="primary" disabled={action.busy || !closed && tasks + labs > 0 && !confirm}
        onClick={() => action.run(change)}>{closed ? 'Возобновить' : 'Закрыть дело'}</button>
    </div>
  </Modal>
}

export function CaseOverview({ file, reload }: Props) {
  const { user, message } = useSession()
  const { summary: row } = file
  const [panel, show] = useState<'edit' | 'status' | 'members'>()
  const action = useAction()
  const close = () => show(undefined)
  const manage = user.role !== 'ASSISTANT'
  const closed = row.status === 'CLOSED'
  const contribute = !closed && user.role !== 'INSPECTOR'
  const path = '/cases/' + row.id
  const href = '#' + path

  async function start() {
    await api(path + '/status', 'PUT', { version: file.version, status: 'IN_PROGRESS' })
    message('Дело взято в работу')
    reload()
  }
  const tiles: [string, StampName, string, string][] = [
    ['evidence', 'search', 'Улики', plural(file.evidenceCount, ['запись', 'записи', 'записей']) + ' в реестре'],
    ['labs', 'lab', 'Экспертизы', plural(file.labCount, ['запрос', 'запроса', 'запросов'])],
    ['tasks', 'tasks', 'Задачи', plural(file.taskCount, ['поручение', 'поручения', 'поручений'])],
    ['materials', 'notes', 'Материалы дела', 'Лица, места и опросы'],
  ]
  if (user.role === 'DETECTIVE') tiles.push(['graph', 'graph', 'Гипотезы и связи', 'Граф дела и версии следствия'])
  if (user.role === 'INSPECTOR' && closed) tiles.push(['hypotheses', 'graph', 'Гипотезы', 'Версии следствия'])
  if (manage) tiles.push(['reports', 'document', 'Итоговый отчёт', 'Сформировать и утвердить'])

  return <>
    <div className="page-title overview-title">
      <div><h1>{row.title}</h1><div className="caption">Дело № {row.number}</div></div>
      {manage && <div className="actions">
        {row.status === 'NEW' && <button className="primary" disabled={action.busy}
          onClick={() => action.run(start)}>Взять в работу</button>}
        {!closed && <button onClick={() => show('edit')}><Icon name="edit" />Изменить</button>}
        <button onClick={() => show('status')}><Icon name={closed ? 'retry' : 'archive'} />
          {closed ? 'Возобновить дело' : 'Закрыть дело'}</button>
      </div>}
    </div>
    <div className="card panel case-summary">
      <div className="case-meta">
        <Status code={row.status}>{caseStates[row.status]}</Status>
        <div className="identity"><Avatar name={row.responsible.fullName} />{row.responsible.fullName}</div>
        <PriorityMark level={row.priority} />
        <span className="muted">{file.closedAt ? 'Закрыто ' + dateTime(file.closedAt) : 'Открыто ' + caseDate(row.openedAt)}</span>
        <button className="link" onClick={() => show('members')}><Icon name="users" />
          {plural(file.members.length, ['участник', 'участника', 'участников'])}</button>
      </div>
      <p className="prose">{file.description}</p>
      <Issue error={action.error} retry={reload} />
      {contribute && <div className="actions">
        <a className="button primary" href={href + '/evidence/new'}><Icon name="plus" />Добавить улику</a>
        <a className="button" href={href + '/tasks/new'}>Назначить задачу</a>
        <a className="button" href={href + '/labs/new'}>
          <span className="lab-caption">Запросить экспертизу</span><span className="lab-short">На экспертизу</span>
        </a>
        {user.role === 'DETECTIVE' && <a className="button" href={href + '/graph'}>Граф связей</a>}
      </div>}
    </div>
    <div className="case-tiles">
      {tiles.map(([target, icon, name, subtitle]) => <a key={target} className="card tile" href={href + '/' + target}>
        <Stamp icon={icon} />
        <div><strong>{name}</strong><small>{subtitle}</small></div>
        <Icon name="right" size={18} />
      </a>)}
    </div>
    {panel === 'edit' && <CaseEditor file={file} reload={reload} close={close} />}
    {panel === 'status' && <ChangeStatus file={file} reload={reload} close={close} />}
    {panel === 'members' && <Modal title="Участники дела" close={close}>
      <div className="dialog-content stack">
        {file.members.map(person => <div key={person.id} className="identity">
          <Avatar name={person.fullName} />
          <div>{person.fullName}<div className="muted">{roles[person.role]}
            {row.responsible.id === person.id && ' · Ответственный'}{!person.active && ' · Доступ закрыт'}
          </div></div>
        </div>)}
        {!closed && user.role === 'DETECTIVE' && row.responsible.id === user.id &&
          <button onClick={() => show('edit')}><Icon name="plus" />Открыть доступ сотрудникам</button>}
      </div>
    </Modal>}
  </>
}
