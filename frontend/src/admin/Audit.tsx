import { useState } from 'react'
import { dateTime, query } from '../format'
import { useDebounced, useLoad, useTitle } from '../hooks'
import { caseStates, roles, taskStates } from '../model'
import type { AuditEntry, Page } from '../model'
import { Choices, Empty, Modal, Pager, Wait } from '../ui/common'
import { Icon } from '../ui/Icon'
import { Facts, PageTitle, RecordTable } from '../ui/records'
import './admin.css'

const kinds: Record<string, string> = {
  USER: 'Пользователь', CASE: 'Дело', EVIDENCE: 'Улика', TASK: 'Задача', LAB: 'Экспертиза',
  REPORT: 'Отчёт', GRAPH: 'Граф', HYPOTHESIS: 'Гипотеза', PERSON: 'Лицо', INTERVIEW: 'Опрос', SCENE: 'Место',
}
const labels: Record<string, string> = {
  LOGIN: 'Вход в систему', LOGOUT: 'Выход из системы', PROFILE_UPDATED: 'Обновление профиля',
  USER_CREATED: 'Создание пользователя', USER_BLOCKED: 'Блокировка пользователя', ACCESS_CHANGED: 'Изменение прав',
  CASE_CREATED: 'Регистрация дела', CASE_UPDATED: 'Обновление дела', CASE_STATUS_CHANGED: 'Смена статуса дела',
  MEMBER_ADDED: 'Допуск к делу', EVIDENCE_CREATED: 'Регистрация улики', EVIDENCE_UPDATED: 'Изменение улики',
  PERSON_CREATED: 'Добавление лица', PERSON_UPDATED: 'Изменение данных лица', SCENE_CREATED: 'Регистрация места',
  SCENE_UPDATED: 'Изменение места', INTERVIEW_CREATED: 'Регистрация опроса', INTERVIEW_UPDATED: 'Изменение протокола',
  GRAPH_UPDATED: 'Изменение графа', HYPOTHESIS_CREATED: 'Новая гипотеза', HYPOTHESIS_UPDATED: 'Изменение гипотезы',
  LAB_CREATED: 'Запрос экспертизы', LAB_ACCEPTED: 'Приём экспертизы в работу', LAB_COMPLETED: 'Заключение лаборатории',
  LAB_ASSESSED: 'Заключение детектива',
  TASK_ASSIGNED: 'Назначение задачи', TASK_START: 'Начало работы', TASK_SUBMIT: 'Сдача результата',
  TASK_FAIL: 'Задача не выполнена', TASK_REASSIGN: 'Смена исполнителя', TASK_EXTEND_DEADLINE: 'Продление срока',
  TASK_CANCEL: 'Отмена задачи', TASK_OVERDUE: 'Истёк срок', TASK_REVIEW: 'Начало проверки',
  TASK_REWORK: 'Возврат на доработку', TASK_ACCEPT: 'Результат принят', REPORT_APPROVED: 'Утверждение отчёта',
}
const fields: Record<string, string> = {
  role: 'Роль', caseIds: 'Допуски к делам', caseId: 'Дело', userId: 'Сотрудник', members: 'Участники',
  from: 'Прежний статус', to: 'Новый статус', status: 'Статус', files: 'Приложено файлов',
  number: 'Номер', deadline: 'Срок', assigneeId: 'Исполнитель', evidenceId: 'Улика', taskId: 'Поручение',
  resultId: 'Заключение', relationships: 'Добавленные связи', fileHash: 'SHA-256', pending: 'Ожидаются заключения',
}
const values: Record<string, string> = { ...roles, ...caseStates, ...taskStates }

function detail(key: string, value: unknown) {
  if (Array.isArray(value)) return value.join(', ') || 'Нет'
  if (key === 'deadline') return dateTime(String(value))
  return values[String(value)] ?? String(value)
}

function objectName(entry: AuditEntry) {
  return (kinds[entry.objectType] ?? entry.objectType) + (entry.objectId ? ' № ' + entry.objectId : '')
}

function author(entry: AuditEntry) {
  if (!entry.actorId) return 'Система'
  return entry.actorName ? entry.actorName + ' (№ ' + entry.actorId + ')' : '№ ' + entry.actorId
}

export function Audit({ actor }: { actor?: string }) {
  const [actorId, setActor] = useState(actor && /^\d+$/.test(actor) ? actor : '')
  const [objectType, choose] = useState('')
  const [page, change] = useState(0)
  const [entry, open] = useState<AuditEntry>()
  const employee = useDebounced(actorId)
  const state = useLoad<Page<AuditEntry>>(query('/admin/audit', { actorId: employee, objectType, page }))
  const rows = state.data
  useTitle('Журнал действий')
  return <>
    <PageTitle title="Журнал действий">
      <button onClick={state.reload} disabled={state.loading}><Icon name="retry" />Обновить</button>
    </PageTitle>
    <div className="toolbar">
      <input className="audit-filter" inputMode="numeric" aria-label="Номер сотрудника" value={actorId}
        placeholder="Номер сотрудника" maxLength={18} onChange={event => {
          change(0)
          setActor(event.target.value.replace(/\D/g, ''))
        }} />
      <select aria-label="Тип записи" value={objectType} onChange={event => { change(0); choose(event.target.value) }}>
        <option value="">Все объекты</option><Choices options={kinds} />
      </select>
      {(actorId || objectType) && <button className="link" onClick={() => { setActor(''); choose(''); change(0) }}>Сбросить</button>}
    </div>
    {!rows ? <Wait state={state} /> : !rows.total ? <Empty title="Записей нет" /> :
      <RecordTable label="Журнал" items={rows.items} columns={['Событие', 'Время', 'Объект', 'Сотрудник']}
        render={item => [<button onClick={() => open(item)}>{labels[item.action] ?? item.action}</button>,
          <time>{dateTime(item.occurredAt)}</time>, objectName(item), author(item)]} />}
    {rows && <div className="list-foot"><span>Всего записей {rows.total}</span>
      <Pager page={rows} onChange={change} /></div>}
    {entry && <Modal title={labels[entry.action] ?? entry.action} close={() => open(undefined)} wide>
      <div className="dialog-content stack">
        <Facts rows={[
          ['Запись', '№ ' + entry.id], ['Когда', dateTime(entry.occurredAt)], ['Объект', objectName(entry)],
          ['Сотрудник', author(entry)],
          ...Object.entries(entry.details).map(([field, value]): [string, string] => [fields[field] ?? field, detail(field, value)]),
        ]} />
      </div>
      {entry.actorId && <div className="dialog-actions">
        <a className="button" href={'#/users/' + entry.actorId}>Карточка сотрудника</a>
      </div>}
    </Modal>}
  </>
}
