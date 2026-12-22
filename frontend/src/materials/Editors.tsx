import type { ReactNode } from 'react'
import { api } from '../api'
import { useDraft } from '../drafts'
import { coordinatesText, localInput, localInstant, parseCoordinates } from '../format'
import { useAction } from '../hooks'
import type { Interview, Participant, Scene } from '../model'
import { useSession } from '../session'
import { Issue, Modal } from '../ui/common'
import { CancelEdit, DraftNotice, FormBody, LocationInput } from '../ui/fields'

type Props = { path: string; done: (id: number) => void; close: () => void }

function Editor({ path, title, item, draft, body, children, close, done }: Props & {
  title: string; item?: { id: number; version: number }
  draft: { restored: boolean; volatile: boolean; discard: () => void; data: { version?: number } }
  body: () => object; children: ReactNode
}) {
  const { message } = useSession()
  const action = useAction()
  const stale = draft.data.version !== item?.version

  async function save() {
    const result = await api<{ id: number }>(item ? path + '/' + item.id : path, item ? 'PUT' : 'POST',
      { ...body(), version: draft.data.version })
    draft.discard()
    message(item ? 'Изменения сохранены' : 'Запись добавлена в материалы дела')
    done(result.id)
  }

  return <Modal title={title} close={close} locked={action.busy} wide>
    <form onSubmit={event => { event.preventDefault(); action.run(save) }}>
      <FormBody busy={action.busy}>
        <DraftNotice draft={draft} />
        {stale && <div className="notice caution">Эта запись изменилась. Сверьте данные перед сбросом черновика.</div>}
        {children}
        <Issue error={action.error} />
      </FormBody>
      <div className="dialog-actions">
        <CancelEdit busy={action.busy} discard={draft.discard} close={close} />
        <button className="primary" disabled={stale || action.busy}>{action.busy ? 'Сохранение…' : 'Сохранить'}</button>
      </div>
    </form>
  </Modal>
}

export function PersonEditor({ person, ...props }: Props & { person?: Participant }) {
  const draft = useDraft(props.path + '/' + (person?.id ?? 'new'), {
    fullName: person?.fullName ?? '', alias: person?.alias ?? '', roleInCase: person?.roleInCase ?? '',
    contacts: person?.contacts ?? '', description: person?.description ?? '', version: person?.version,
  })
  const { data, update } = draft
  return <Editor {...props} title={person ? 'Изменить сведения о лице' : 'Добавить лицо'}
    item={person} draft={draft} body={() => data}>
    <label>Имя и фамилия
      <input required maxLength={250} value={data.fullName} onChange={event => update({ fullName: event.target.value })} />
    </label>
    <div className="two">
      <label>Роль в деле
        <input required maxLength={40} list="roles" value={data.roleInCase} onChange={event => update({ roleInCase: event.target.value })} />
        <datalist id="roles">{['Свидетель', 'Потерпевший', 'Подозреваемый', 'Заявитель', 'Эксперт'].map(role =>
          <option key={role}>{role}</option>)}</datalist>
      </label>
      <label>Псевдоним
        <input maxLength={120} value={data.alias} onChange={event => update({ alias: event.target.value })} />
      </label>
    </div>
    <label>Контакты
      <textarea rows={2} maxLength={2000} value={data.contacts} onChange={event => update({ contacts: event.target.value })} />
    </label>
    <label>Примечания
      <textarea rows={4} maxLength={10000} value={data.description} onChange={event => update({ description: event.target.value })} />
    </label>
  </Editor>
}

export function SceneEditor({ scene, ...props }: Props & { scene?: Scene }) {
  const draft = useDraft(props.path + '/' + (scene?.id ?? 'new'), {
    address: scene?.address ?? '', observedAt: scene?.observedAt ? localInput(scene.observedAt) : '',
    coordinates: coordinatesText(scene?.coordinates), description: scene?.description ?? '', version: scene?.version,
  })
  const { data, update } = draft
  return <Editor {...props} title={scene ? 'Изменить место' : 'Добавить место'} item={scene} draft={draft}
    body={() => ({ ...data, coordinates: parseCoordinates(data.coordinates),
      observedAt: data.observedAt ? localInstant(data.observedAt) : null })}>
    <label>Адрес
      <input required maxLength={2000} value={data.address} onChange={event => update({ address: event.target.value })} />
    </label>
    <div className="two">
      <label>Дата и время осмотра
        <input type="datetime-local" value={data.observedAt} max={localInput()}
          onChange={event => update({ observedAt: event.target.value })} />
      </label>
      <LocationInput value={data.coordinates} change={coordinates => update({ coordinates })} />
    </div>
    <label>Описание
      <textarea required rows={6} maxLength={20000} value={data.description} onChange={event => update({ description: event.target.value })} />
    </label>
  </Editor>
}

export function InterviewEditor({ interview, people, ...props }: Props & { interview?: Interview; people: Participant[] }) {
  const draft = useDraft(props.path + '/' + (interview?.id ?? 'new'), {
    personId: interview?.personId ?? 0, interviewedAt: localInput(interview?.interviewedAt),
    credibility: interview?.credibility == null ? '' : String(Number((interview.credibility * 100).toFixed(2))),
    transcript: interview?.transcript ?? '', version: interview?.version,
  })
  const { data, update } = draft
  return <Editor {...props} title={interview ? 'Изменить опрос' : 'Записать опрос'} item={interview} draft={draft}
    body={() => ({ ...data, interviewedAt: localInstant(data.interviewedAt),
      credibility: data.credibility === '' ? null : Number((Number(data.credibility) / 100).toFixed(4)) })}>
    <label>Опрошенный
      <select required value={data.personId || ''} onChange={event => update({ personId: Number(event.target.value) })}>
        <option value="">Выберите человека</option>
        {people.map(p => <option key={p.id} value={p.id}>{p.fullName} · {p.roleInCase}</option>)}
      </select>
    </label>
    <div className="two">
      <label>Дата и время опроса
        <input required type="datetime-local" value={data.interviewedAt} max={localInput()}
          onChange={event => update({ interviewedAt: event.target.value })} />
      </label>
      <label>Достоверность, %
        <input type="number" step="0.01" min={0} max={100} value={data.credibility}
          onChange={event => update({ credibility: event.target.value })} />
      </label>
    </div>
    <label>Протокол
      <textarea required rows={8} maxLength={100000} value={data.transcript} onChange={event => update({ transcript: event.target.value })} />
    </label>
  </Editor>
}
