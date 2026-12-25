import { useState } from 'react'
import { dateTime, query } from '../format'
import { go, useLoad, useTitle } from '../hooks'
import { labStates } from '../model'
import type { CaseDetail, Lab } from '../model'
import { useSession } from '../session'
import { Choices, Empty, Search, Status, Wait } from '../ui/common'
import { Icon } from '../ui/Icon'
import { PageTitle, RecordTable, RecordTitle } from '../ui/records'
import { CasePicker } from './CasePicker'
import { LabCreator } from './LabCreator'
import { LabDetails } from './LabDetails'

export function Labs({ file, selected, evidenceId }: { file?: CaseDetail; selected?: string; evidenceId?: string }) {
  const { user } = useSession()
  const [q, search] = useState('')
  const [status, filter] = useState('')
  const [mine, own] = useState(false)
  const path = file ? '/cases/' + file.summary.id + '/labs' : '/labs'
  const state = useLoad<Lab[]>(query('/labs', { caseId: file?.summary.id }))
  const canCreate = ['ASSISTANT', 'DETECTIVE'].includes(user.role) && file?.summary.status !== 'CLOSED'
  const analyst = user.role === 'LAB_ANALYST'
  const title = analyst ? 'Запросы на экспертизу' : 'Экспертизы'
  useTitle(title)
  const item = selected === 'active' && file
    ? state.data?.find(row => row.evidenceId === Number(evidenceId) && !row.result)
    : state.data?.find(row => row.id === Number(selected))
  const term = q.trim().toLowerCase()
  const rows = state.data?.filter(row => (!status || row.status === status) && (!mine || row.analystId === user.id) &&
    [row.analysisType, row.caseNumber, row.caseTitle, row.number, row.evidenceTitle, row.inventoryNumber]
      .join(' ').toLowerCase().includes(term))
  const close = () => go(path)

  return <>
    <PageTitle title={title} caption={file ? 'Дело № ' + file.summary.number : analyst ? 'Лаборатория' : undefined}>
      {canCreate && <a className="button primary" href={'#' + path + '/new'}><Icon name="plus" />Запросить экспертизу</a>}
    </PageTitle>
    <div className="toolbar">
      <Search value={q} label="Вид исследования, дело или улика" onChange={search} />
      <select aria-label="Статус запроса" value={status} onChange={event => filter(event.target.value)}>
        <option value="">Все статусы</option><Choices options={labStates} />
      </select>
      {analyst && <label className="check"><input type="checkbox" checked={mine}
        onChange={event => own(event.target.checked)} />Только мои</label>}
    </div>
    {!rows ? <Wait state={state} /> : !rows.length ? <Empty title={q || status || mine ? 'Запросы не найдены' : 'Запросов пока нет'} /> :
      <RecordTable items={rows} label={title} columns={['Исследование', 'Улика', 'Статус', 'Лаборант', 'Срок']}
        render={row => [
          <RecordTitle href={path + '/' + row.id} subtitle={row.number + (file ? '' : ' «' + row.caseTitle + '»')}>
            {row.analysisType}</RecordTitle>,
          <span>{row.evidenceTitle}<small>{row.inventoryNumber}</small></span>,
          <Status code={row.status}>{labStates[row.status]}</Status>, row.analystName ?? 'Общая очередь',
          <time className={row.taskStatus === 'OVERDUE' ? 'danger' : ''}>{dateTime(row.deadline)}</time>,
        ]} />}
    {selected === 'new' && canCreate ? file ? <LabCreator file={file} evidenceId={evidenceId} requests={state.data ?? []} close={close} /> :
      <CasePicker section="labs" close={close} /> :
      item ? <LabDetails key={item.id} item={item} close={close} reload={state.reload} /> :
      selected && state.data && <div className="notice caution">Этот запрос недоступен.
        <button className="link" onClick={close}>К списку</button>
      </div>}
  </>
}
