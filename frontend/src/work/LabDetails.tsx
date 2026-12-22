import { useState } from 'react'
import { api, upload } from '../api'
import { useDraft } from '../drafts'
import { dateTime } from '../format'
import { useAction, useDebounced, useLoad } from '../hooks'
import { labStates, taskStates } from '../model'
import type { Lab } from '../model'
import { useSession } from '../session'
import { Attachments, Issue, Modal, Status } from '../ui/common'
import { DraftNotice, FormBody, FilePicker } from '../ui/fields'
import { Facts } from '../ui/records'

function resource(item: Lab) {
  return '/cases/' + item.caseId + '/labs/' + item.id
}

function Substances() {
  const [index, select] = useState(0)
  const { data, error, loading, reload } = useLoad<{ name: string; description: string }[]>('/labs/substances')
  const pending = useDebounced(loading, 400, false)
  if (loading) return pending ? <small role="status">Загрузка справочника…</small> : null
  if (error) return <Issue error={error} retry={reload} />
  if (!data?.length) return null
  return <details>
    <summary>Справочник веществ</summary>
    <label>Вещество
      <select value={index} onChange={event => select(event.target.selectedIndex)}>
        {data.map((item, i) => <option key={i} value={i}>{item.name}</option>)}
      </select>
    </label>
    <p className="prose">{data[index].description}</p>
  </details>
}

function Conclusion({ item, done, close }: { item: Lab; done: (result: Lab) => void; close: () => void }) {
  const action = useAction()
  const [progress, setProgress] = useState<number>()
  const draft = useDraft(resource(item), { version: item.version, conclusion: '', resultText: '' })
  const { data, update } = draft

  async function submit() {
    if (!draft.filesReady) return
    setProgress(0)
    try {
      const completed = await upload<Lab>(resource(item) + '/result', 'POST', data, draft.files, setProgress)
      draft.discard()
      done(completed)
    } finally {
      setProgress(undefined)
    }
  }

  return <Modal title="Заключение лаборатории" close={close} locked={action.busy} wide>
    <form onSubmit={event => { event.preventDefault(); action.run(submit) }}>
      <FormBody busy={action.busy}>
        <div><strong>{item.analysisType} · {item.inventoryNumber}</strong><p className="prose">{item.questions}</p></div>
        <DraftNotice draft={draft} />
        <Substances />
        <label>Ход исследования (необязательно)
          <textarea rows={4} maxLength={100000} value={data.resultText}
            onChange={event => update({ resultText: event.target.value })} />
        </label>
        <label>Заключение
          <textarea required rows={6} maxLength={100000} value={data.conclusion}
            onChange={event => update({ conclusion: event.target.value })} />
          <small>{data.conclusion.length.toLocaleString('ru')} из 100 000 знаков</small>
        </label>
        <FilePicker draft={draft} progress={progress} />
        <small>После отправки изменить заключение нельзя.</small>
        <Issue error={action.error} />
      </FormBody>
      <div className="dialog-actions">
        <button type="button" onClick={close} disabled={action.busy}>Назад</button>
        <button className="primary" disabled={action.busy || !draft.filesReady}>
          {action.busy ? 'Отправка…' : 'Отправить заключение'}
        </button>
      </div>
    </form>
  </Modal>
}

export function LabDetails({ item, close, reload }: { item: Lab; close: () => void; reload: () => void }) {
  const { user, message } = useSession()
  const [edit, show] = useState(false)
  const [updated, setUpdated] = useState<Lab>()
  const action = useAction()
  const lab = updated && updated.version > item.version ? updated : item
  const path = resource(lab)
  const result = lab.result
  const analyst = user.role === 'LAB_ANALYST'

  function done(next: Lab) {
    setUpdated(next)
    message(next.result ? 'Заключение отправлено' : 'Запрос принят в работу')
    show(false)
    reload()
  }

  if (edit) return <Conclusion item={lab} close={() => show(false)} done={done} />
  return <Modal title={lab.analysisType} close={close} locked={action.busy} wide>
    <div className="dialog-content stack work-details">
      <div className="work-title">
        <span className="number">{lab.number}</span>
        <Status code={lab.status}>{labStates[lab.status]}</Status>
        {lab.caseClosed && <Status code="CLOSED">Дело закрыто</Status>}
      </div>
      {analyst ? <div className="muted">Дело № {lab.caseNumber} · {lab.caseTitle}</div> :
        <a className="case-link" href={'#/cases/' + lab.caseId}>Дело № {lab.caseNumber} · {lab.caseTitle}</a>}
      <Facts rows={[
        ['Запрос от', dateTime(lab.createdAt)], ['Срок', dateTime(lab.deadline)],
        ['Лаборант', lab.analystName ?? 'Общая очередь'],
        ['Поручение П-' + lab.taskId, taskStates[lab.taskStatus]],
      ]} />
      <section className="detail-block">
        <h3>{lab.inventoryNumber} · {lab.evidenceTitle}</h3>
        <p className="prose">{lab.evidenceDescription}</p>
        <Attachments files={lab.evidenceFiles} path={id => path + '/files/' + id + '?evidence=true'} />
        {!analyst && <a className="case-link" href={'#/cases/' + lab.caseId + '/evidence/' + lab.evidenceId}>К карточке улики</a>}
      </section>
      <section className="detail-block"><h3>Вопросы эксперту</h3><p className="prose">{lab.questions}</p></section>
      {result && <section className="detail-block">
        <h3>Заключение</h3>
        <small>{lab.analystName} · {dateTime(result.completedAt)}</small>
        <p className="prose">{result.conclusion}</p>
        {result.resultText && <details><summary>Ход исследования</summary><p className="prose">{result.resultText}</p></details>}
        <Attachments files={result.files} path={id => path + '/files/' + id} />
      </section>}
      <Issue error={action.error} retry={reload} />
    </div>
    {analyst && !lab.caseClosed && !result && <div className="dialog-actions">
      {lab.status === 'CREATED' ? <button className="primary" disabled={action.busy}
        onClick={() => action.run(async () => done(await api<Lab>(path + '/accept', 'PUT', { version: lab.version })))}>
        Принять в работу
      </button> : <button className="primary" onClick={() => show(true)}>Внести заключение</button>}
    </div>}
  </Modal>
}
