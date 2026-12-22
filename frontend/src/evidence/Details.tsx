import { useState } from 'react'
import { coordinatesText, dateTime } from '../format'
import { useLoad } from '../hooks'
import { evidenceStates, evidenceTypes } from '../model'
import type { Employee, Evidence, Revision } from '../model'
import { useSession } from '../session'
import { Attachments, Modal, PriorityMark, Status, Wait } from '../ui/common'
import { Icon } from '../ui/Icon'
import { Facts } from '../ui/records'

export function EvidenceDetails({ item, members, close, edit }: {
  item: Evidence; members: Employee[]; close: () => void; edit?: () => void
}) {
  const { user } = useSession()
  const path = '/cases/' + item.caseId + '/evidence/' + item.id
  const [history, setHistory] = useState(false)
  const versions = useLoad<Revision[]>(history ? path + '/history' : null)

  function name(id: number) {
    return id === user.id ? user.fullName : members.find(m => m.id === id)?.fullName || 'Сотрудник № ' + id
  }
  return <Modal title={item.title} close={close} wide>
    <div className="dialog-content stack">
      <div className="case-meta">
        <span className="number">{item.inventoryNumber}</span>
        <Status code={item.status}>{evidenceStates[item.status]}</Status>
        <PriorityMark level={item.importance} feminine />
        {item.status === 'UNDER_EXAMINATION' && user.role !== 'AGENT' &&
          <a className="case-link" href={'#/cases/' + item.caseId + '/labs/active/' + item.id}>Открыть запрос</a>}
      </div>
      <p className="prose">{item.description}</p>
      <Facts rows={[
        ['Тип улики', evidenceTypes[item.type]], ['Обнаружена', dateTime(item.foundAt)],
        ['Место', item.location], ['Координаты', coordinatesText(item.coordinates)],
        ['Зарегистрировал', name(item.createdBy)], ['Дата регистрации', dateTime(item.createdAt)],
      ]} />
      <Attachments files={item.files} path={id => path + '/files/' + id} />
      <details className="detail-block" onToggle={event => setHistory(event.currentTarget.open)}>
        <summary>История описания</summary>
        {history && (versions.data ? versions.data.map(entry => <div className="entry" key={entry.revision}>
          <small>Версия {entry.revision} · {name(entry.changedBy)} · {dateTime(entry.changedAt)}</small>
          <p className="prose">{entry.description}</p>
        </div>) : <Wait state={versions} />)}
      </details>
    </div>
    {edit && <div className="dialog-actions">
      <button onClick={edit}><Icon name="edit" />Изменить</button>
      {user.role !== 'AGENT' && <a className="button primary"
        href={'#/cases/' + item.caseId + '/labs/new/' + item.id}><Icon name="lab" />Запросить экспертизу</a>}
    </div>}
  </Modal>
}
