import { useState } from 'react'
import { dateTime, query } from '../format'
import { go, useDebounced, useLoad, useTitle } from '../hooks'
import { evidenceStates, evidenceTypes } from '../model'
import type { CaseDetail, CaseOption, Evidence, Task } from '../model'
import { useSession } from '../session'
import { Choices, Empty, Modal, PriorityMark, Search, Status, Wait } from '../ui/common'
import { Icon } from '../ui/Icon'
import { PageTitle, RecordTable, RecordTitle } from '../ui/records'
import { EvidenceDetails } from './Details'
import { EvidenceEditor } from './Editor'

export function EvidencePage({ file, selected, caseId }: { file?: CaseDetail; selected?: string; caseId?: number }) {
  const { user } = useSession()
  const [editing, edit] = useState(false)
  const [q, search] = useState('')
  const [kind, filter] = useState('')
  const term = useDebounced(q.trim())
  const path = file ? '/cases/' + file.summary.id + '/evidence' : '/field'
  const state = useLoad<Evidence[]>(file ? query(path, { q: term }) : '/field/evidence')
  const assignments = useLoad<Task[]>(file ? null : '/tasks')
  const parents = new Map<number, CaseOption>()
  if (file && file.summary.status !== 'CLOSED' && user.role !== 'INSPECTOR') parents.set(file.summary.id, file.summary)
  assignments.data?.forEach(task => {
    if (!task.caseClosed && task.status !== 'CANCELLED') {
      parents.set(task.caseId, { id: task.caseId, number: task.caseNumber, title: task.caseTitle })
    }
  })
  const item = selected ? state.data?.find(entry => entry.id === Number(selected)) : undefined
  const parent = parents.get(file?.summary.id ?? caseId ?? item?.caseId ?? 0)
  const rows = state.data?.filter(entry => (!kind || entry.type === kind) &&
    (file || [entry.title, entry.inventoryNumber, entry.description, entry.location].join(' ').toLowerCase().includes(term.toLowerCase())))
  const title = file ? 'Улики' : 'Мои улики'
  useTitle(title)
  const close = () => go(path)
  const writable = parent && item?.status !== 'UNDER_EXAMINATION'

  function dialog() {
    if (!selected) return null
    if (!file && !assignments.data) return <Modal title="Допуск к делу" close={close}><Wait state={assignments} /></Modal>
    if (selected === 'new' && !file && !caseId) {
      return <Modal title="Выберите дело" close={close}>
        <div className="dialog-content stack">
          {[...parents.values()].map(entry => <a key={entry.id} className="button"
            href={'#/field/new/' + entry.id}>№ {entry.number} · {entry.title}</a>)}
          {!parents.size && <Empty title="Нет открытых дел с вашими поручениями" />}
        </div>
      </Modal>
    }
    if (parent && writable && (selected === 'new' || editing && item)) {
      return <EvidenceEditor item={item} parent={parent} close={editing ? () => edit(false) : close}
        reload={state.reload} saved={result => { edit(false); state.reload(); go(path + '/' + result.id) }} />
    }
    if (item) return <EvidenceDetails item={item} close={close} members={file?.members ?? []}
      caseNumber={file?.summary.number ?? parent?.number} edit={writable ? () => edit(true) : undefined} />
    if (state.loading) return null
    return <Modal title="Улика недоступна" close={close}>
      <div className="dialog-content">Проверьте доступ к делу и статус поручения.</div>
    </Modal>
  }

  return <>
    <PageTitle title={title} caption={file ? 'Дело № ' + file.summary.number : user.fullName}>
      {parents.size > 0 && <a href={'#' + path + '/new'} className="button primary"><Icon name="plus" />Добавить улику</a>}
    </PageTitle>
    <div className="toolbar">
      <Search value={q} label="Название, номер или описание" onChange={search} />
      <select aria-label="Тип улики" value={kind} onChange={event => filter(event.target.value)}>
        <option value="">Все типы</option><Choices options={evidenceTypes} />
      </select>
    </div>
    {assignments.error && <Wait state={assignments} />}
    {!rows ? <Wait state={state} /> : !rows.length ? <Empty title={kind || term ? 'Улики не найдены' : 'Улик пока нет'} /> :
      <RecordTable items={rows} label={title} columns={['Улика', 'Тип', 'Важность', 'Статус', 'Обнаружена']}
        render={entry => [
          <RecordTitle href={path + '/' + entry.id} subtitle={entry.inventoryNumber + (entry.files.length ? ' · Вложений ' + entry.files.length : '')}>
            {entry.title}</RecordTitle>,
          evidenceTypes[entry.type], <PriorityMark level={entry.importance} feminine />,
          <Status code={entry.status}>{evidenceStates[entry.status]}</Status>, <time>{dateTime(entry.foundAt)}</time>,
        ]} />}
    {dialog()}
  </>
}
