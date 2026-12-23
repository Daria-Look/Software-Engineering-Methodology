import { useState } from 'react'
import { dateTime, query } from '../format'
import { go, useLoad, useTitle } from '../hooks'
import { taskStates } from '../model'
import type { CaseDetail, Task } from '../model'
import { useSession } from '../session'
import { Choices, Empty, PriorityMark, Search, Status, Wait } from '../ui/common'
import { Icon } from '../ui/Icon'
import { PageTitle, RecordTable, RecordTitle } from '../ui/records'
import { CasePicker } from './CasePicker'
import { TaskCreator } from './TaskCreator'
import { TaskDetails } from './TaskDetails'

export function Tasks({ file, selected }: { file?: CaseDetail; selected?: string }) {
  const { user } = useSession()
  const [q, search] = useState('')
  const [status, filter] = useState('')
  const [mine, own] = useState(false)
  const path = file ? '/cases/' + file.summary.id + '/tasks' : '/tasks'
  const state = useLoad<Task[]>(query('/tasks', { caseId: file?.summary.id }))
  const canAssign = ['ASSISTANT', 'DETECTIVE'].includes(user.role) && file?.summary.status !== 'CLOSED'
  const agent = user.role === 'AGENT'
  const title = agent ? 'Мои задачи' : 'Задачи'
  useTitle(title)
  const item = selected && state.data?.find(row => row.id === Number(selected))
  const term = q.trim().toLowerCase()
  const rows = state.data?.filter(row => (!status || row.status === status) && (!mine || row.assigneeId === user.id) &&
    [row.title, row.caseNumber, row.caseTitle, row.number, row.assigneeName].join(' ').toLowerCase().includes(term))
  const close = () => go(path)

  return <>
    <PageTitle title={title} caption={file ? 'Дело № ' + file.summary.number : agent ? user.fullName : undefined}>
      {canAssign && <a className="button primary" href={'#' + path + '/new'}><Icon name="plus" />Назначить задачу</a>}
    </PageTitle>
    <div className="toolbar">
      <Search value={q} label="Название задачи или дела" onChange={search} />
      <select aria-label="Статус задачи" value={status} onChange={event => filter(event.target.value)}>
        <option value="">Все статусы</option><Choices options={taskStates} />
      </select>
      {user.role === 'ASSISTANT' && <label className="check"><input type="checkbox" checked={mine}
        onChange={event => own(event.target.checked)} />Только мои</label>}
    </div>
    {!rows ? <Wait state={state} /> : !rows.length ? <Empty title={q || status || mine ? 'Задачи не найдены' : 'Задач пока нет'} /> :
      <RecordTable items={rows} label={title} columns={['Задача', 'Статус', 'Приоритет', ...(agent ? [] : ['Исполнитель']), 'Срок']}
        render={row => [
          <RecordTitle href={path + '/' + row.id} subtitle={row.number + (file ? '' : ' «' + row.caseTitle + '»')}>
            {row.title}</RecordTitle>,
          <Status code={row.status}>{taskStates[row.status]}</Status>, <PriorityMark level={row.priority} />,
          ...(agent ? [] : [row.assigneeName]),
          <time className={row.status === 'OVERDUE' ? 'danger' : ''}>{dateTime(row.deadline)}</time>,
        ]} />}
    {selected === 'new' && canAssign ? file ? <TaskCreator file={file} close={close} /> :
      <CasePicker section="tasks" close={close} /> :
      item ? <TaskDetails task={item} file={file} close={close} reload={state.reload} /> :
      selected && state.data && <div className="notice caution">Эта задача недоступна.
        <button className="link" onClick={close}>К списку</button>
      </div>}
  </>
}
