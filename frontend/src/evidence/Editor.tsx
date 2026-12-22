import { useState } from 'react'
import { upload } from '../api'
import { useDraft } from '../drafts'
import { coordinatesText, localInput, localInstant, parseCoordinates } from '../format'
import { useAction } from '../hooks'
import { evidenceTypes } from '../model'
import type { CaseOption, Evidence, Priority } from '../model'
import { useSession } from '../session'
import { Choices, Issue, Modal } from '../ui/common'
import { CancelEdit, DraftNotice, FormBody, FilePicker, LocationInput } from '../ui/fields'

type Props = {
  parent: CaseOption
  item?: Evidence
  saved: (item: Evidence) => void
  close: () => void
  reload: () => void
}

export function EvidenceEditor({ parent, item, saved, close, reload }: Props) {
  const { message } = useSession()
  const action = useAction()
  const [progress, setProgress] = useState<number>()
  const draft = useDraft('evidence.' + parent.id + '.' + (item?.id ?? 'new'), {
    title: item?.title ?? '', type: item?.type ?? 'MATERIAL' as Evidence['type'],
    importance: item?.importance ?? 'MEDIUM' as Priority,
    description: item?.description ?? '', location: item?.location ?? '',
    foundAt: localInput(item?.foundAt), coordinates: coordinatesText(item?.coordinates),
    version: item?.version, clientRequestId: item ? undefined : crypto.randomUUID(),
  })
  const { data, update } = draft
  const stale = item && data.version !== item.version

  async function submit() {
    if (!draft.filesReady || stale) return
    const path = '/cases/' + parent.id + '/evidence'
    const body = { ...data, coordinates: parseCoordinates(data.coordinates),
      foundAt: item && data.foundAt === localInput(item.foundAt) ? item.foundAt : localInstant(data.foundAt) }
    setProgress(0)
    try {
      const result = await upload<Evidence>(item ? path + '/' + item.id : path, item ? 'PUT' : 'POST',
        body, draft.files, setProgress)
      draft.discard()
      message(item ? 'Изменения сохранены' : 'Улика ' + result.inventoryNumber + ' зарегистрирована')
      saved(result)
    } finally {
      setProgress(undefined)
    }
  }

  return <Modal title={item ? 'Изменить улику ' + item.inventoryNumber : 'Новая улика'} close={close} locked={action.busy} wide>
    <form onSubmit={event => { event.preventDefault(); action.run(submit) }}>
      <FormBody busy={action.busy}>
        <div className="muted">Дело № {parent.number} · {parent.title}</div>
        <DraftNotice draft={draft} />
        {stale && <div className="notice caution">Улику уже изменили. Сохраните нужные фрагменты перед сбросом черновика.
          <button type="button" className="link" onClick={draft.discard}>Загрузить с сервера</button>
        </div>}
        <label>Название улики
          <input required maxLength={250} value={data.title} onChange={event => update({ title: event.target.value })} />
        </label>
        <div className="two">
          <label>Тип улики
            <select value={data.type} onChange={event => update({ type: event.target.value as Evidence['type'] })}>
              <Choices options={evidenceTypes} />
            </select>
          </label>
          <label>Важность
            <select value={data.importance} onChange={event => update({ importance: event.target.value as Priority })}>
              <Choices options={{ HIGH: 'Высокая', MEDIUM: 'Средняя', LOW: 'Низкая' }} />
            </select>
          </label>
        </div>
        <label>Описание
          <textarea required rows={4} maxLength={30000} value={data.description}
            onChange={event => update({ description: event.target.value })} />
        </label>
        <label>Место обнаружения
          <input required maxLength={2000} value={data.location} onChange={event => update({ location: event.target.value })} />
        </label>
        <div className="two">
          <label>Когда обнаружили
            <input required type="datetime-local" value={data.foundAt} max={localInput()}
              onChange={event => update({ foundAt: event.target.value })} />
          </label>
          <LocationInput value={data.coordinates} change={coordinates => update({ coordinates })} />
        </div>
        <FilePicker draft={draft} progress={progress} />
        <Issue error={action.error} retry={action.issue?.status === 409 ? reload : undefined} />
      </FormBody>
      <div className="dialog-actions">
        <CancelEdit busy={action.busy} discard={draft.discard} close={close} />
        <button className="primary" disabled={action.busy || stale || !draft.filesReady}>
          {action.busy ? 'Сохранение…' : item ? 'Сохранить' : 'Зарегистрировать'}
        </button>
      </div>
    </form>
  </Modal>
}
