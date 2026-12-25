import { api } from '../api'
import { useDraft } from '../drafts'
import { dateTime, localInput, localInstant } from '../format'
import { go, useAction, useLoad } from '../hooks'
import type { CaseDetail, Evidence, Lab } from '../model'
import { useSession } from '../session'
import { Issue, Modal, Wait } from '../ui/common'
import { CancelEdit, DraftNotice, FormBody } from '../ui/fields'
import { Icon } from '../ui/Icon'
import { Facts } from '../ui/records'

export function LabRequestLink({ caseId, evidenceId }: { caseId: number; evidenceId?: number }) {
  const path = '#/cases/' + caseId + '/labs/new'
  return <a className={evidenceId ? 'button primary' : 'button'} href={evidenceId ? path + '/' + evidenceId : path}>
    {evidenceId && <Icon name="lab" />}
    <span className="lab-caption">Запросить экспертизу</span><span className="lab-short">На экспертизу</span>
  </a>
}

export function LabCreator({ file, evidenceId, close, requests }: {
  file: CaseDetail; evidenceId?: string; close: () => void; requests: Lab[]
}) {
  const { message } = useSession()
  const base = '/cases/' + file.summary.id
  const path = base + '/labs'
  const state = useLoad<Evidence[]>(base + '/evidence')
  const analysts = file.members.filter(person => person.active && person.role === 'LAB_ANALYST')
  const draft = useDraft(path + '/' + (evidenceId ?? 'new'), {
    analysisType: '', questions: '', evidenceId: evidenceId ?? '', analystId: '', deadline: '',
  })
  const { data, update } = draft
  const action = useAction()
  const selected = state.data?.find(item => item.id === Number(data.evidenceId))
  const existing = requests.find(r => r.evidenceId === Number(data.evidenceId) && !r.result)
  const conflict = action.issue?.code === 'ACTIVE_LAB' ? action.issue.details : null
  const active = existing?.id ?? Number(conflict?.requestId)

  async function submit() {
    const result = await api<Lab>(path, 'POST', {
      ...data, evidenceId: Number(data.evidenceId), analystId: Number(data.analystId) || null,
      deadline: localInstant(data.deadline),
    })
    draft.discard()
    message('Запрос ' + result.number + ' направлен в лабораторию')
    go(path + '/' + result.id)
  }

  return <Modal title="Запросить экспертизу" close={close} locked={action.busy} wide>
    <form onSubmit={event => { event.preventDefault(); action.run(submit) }}>
      <FormBody busy={action.busy}>
        <div className="muted">Дело № {file.summary.number} «{file.summary.title}»</div>
        <DraftNotice draft={draft} />
        {!state.data ? <Wait state={state} /> : !state.data.length ? <div className="notice caution">
          Сначала зарегистрируйте улику.<a className="button" href={'#' + base + '/evidence/new'}>Добавить улику</a>
        </div> : <label>Улика
          <select required value={data.evidenceId} onChange={event => { action.clear(); update({ evidenceId: event.target.value }) }}>
            <option value="">Выберите улику</option>
            {state.data.map(item => <option key={item.id} value={item.id}>{item.inventoryNumber} «{item.title}»
              {item.status === 'UNDER_EXAMINATION' && ' (на экспертизе)'}</option>)}
          </select>
        </label>}
        {!!active && <div className="notice caution">
          Улика уже на экспертизе.
          <a className="button" href={'#' + path + '/' + active}>Открыть запрос {existing?.number ?? String(conflict?.number)}</a>
        </div>}
        {selected && <details>
          <summary>Обстоятельства дела и описание улики</summary>
          <div className="detail-block">
            <p className="prose">{file.description}</p>
            <Facts rows={[[ 'Место обнаружения', selected.location ], ['Когда', dateTime(selected.foundAt)]]} />
            <p className="prose">{selected.description}</p>
          </div>
        </details>}
        <label>Вид исследования
          <input required maxLength={80} value={data.analysisType} onChange={event => update({ analysisType: event.target.value })} />
        </label>
        <label>Вопросы эксперту
          <textarea required rows={5} maxLength={12000} value={data.questions}
            onChange={event => update({ questions: event.target.value })} />
        </label>
        <div className="two">
          <label>Срок исследования
            <input required type="datetime-local" value={data.deadline} min={localInput()}
              onChange={event => update({ deadline: event.target.value })} />
          </label>
          <label>Лаборант
            <select value={data.analystId} onChange={event => update({ analystId: event.target.value })}>
              <option value="">Общая очередь</option>
              {analysts.map(person => <option key={person.id} value={person.id}>{person.fullName}</option>)}
            </select>
          </label>
        </div>
        {!analysts.length && <div className="notice caution">К делу нужно допустить лаборанта.
          <a className="button" href={'#' + base}>К делу</a></div>}
        {!conflict && <Issue error={action.error} />}
      </FormBody>
      <div className="dialog-actions">
        <CancelEdit busy={action.busy} discard={draft.discard} close={close} />
        <button className="primary" disabled={action.busy || !state.data?.length || !!active || !analysts.length}>
          {action.busy ? 'Отправка…' : 'Отправить запрос'}
        </button>
      </div>
    </form>
  </Modal>
}
