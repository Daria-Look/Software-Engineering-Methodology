import { caseDate, dateTime } from '../format'
import { useLoad, useTitle } from '../hooks'
import { caseStates, taskStates } from '../model'
import type { CaseRow, Task } from '../model'
import { Breadcrumb, Empty, PriorityMark, Status, Wait } from '../ui/common'
import { PageTitle, RecordTable, RecordTitle } from '../ui/records'
import { Icon } from '../ui/Icon'

type Brief = Omit<CaseRow, 'responsible' | 'category'> & { description: string }

export function FieldCase({ id }: { id: number }) {
  const state = useLoad<Brief>('/cases/' + id)
  const tasks = useLoad<Task[]>('/tasks?caseId=' + id)
  const file = state.data
  useTitle(file?.title ?? 'Дело')
  const canAdd = file?.status !== 'CLOSED' && tasks.data?.some(task => task.status !== 'CANCELLED')
  return <div className="wrap page">
    <Breadcrumb items={[['Мои задачи', '/tasks'], [file ? 'Дело № ' + file.number : 'Дело']]} />
    {!file ? <Wait state={state} /> : <>
      <PageTitle title={file.title} caption={'Дело № ' + file.number}>
        {canAdd && <a className="button primary" href={'#/field/new/' + id}><Icon name="plus" />Добавить улику</a>}
      </PageTitle>
      <section className="card panel case-summary">
        <div className="case-meta">
          <Status code={file.status}>{caseStates[file.status]}</Status>
          <PriorityMark level={file.priority} />
          <span className="muted">Открыто {caseDate(file.openedAt)}</span>
        </div>
        <p className="prose">{file.description}</p>
      </section>
      {!tasks.data ? <Wait state={tasks} /> : !tasks.data.length ? <Empty title="У вас нет задач по этому делу" /> :
        <RecordTable items={tasks.data} label="Мои задачи по делу" columns={['Задача', 'Статус', 'Приоритет', 'Срок']}
          render={task => [
            <RecordTitle href={'/tasks/' + task.id} subtitle={task.number}>{task.title}</RecordTitle>,
            <Status code={task.status}>{taskStates[task.status]}</Status>, <PriorityMark level={task.priority} />,
            <time className={task.status === 'OVERDUE' ? 'danger' : ''}>{dateTime(task.deadline)}</time>,
          ]} />}
    </>}
  </div>
}
