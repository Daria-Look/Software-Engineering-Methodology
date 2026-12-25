import { useEffect, useRef } from 'react'
import { api, ApiError } from '../api'
import { useDraft } from '../drafts'
import { useAction } from '../hooks'
import { theoryStates } from '../model'
import type { Analysis, Fact, NodeRef, Theory, TheoryStatus } from '../model'
import { useSession } from '../session'
import { Choices, Issue, Modal } from '../ui/common'
import { CancelEdit, DraftNotice, FormBody } from '../ui/fields'
import { Icon } from '../ui/Icon'
import { key } from './layout'
import { EdgeList, FactPicker, LinkForm, newLink } from './Links'

export type Edition = { type: 'link' | 'theory'; source?: NodeRef; target?: NodeRef; theoryId?: number }

interface Props {
  path: string; edit: Edition; analysis: Analysis
  close: () => void; saved: (next: Analysis, theory?: Theory) => void; reload: () => void
}

function fraction(value: string) {
  return Number((Number(value) / 100).toFixed(4))
}

export function GraphEditor({ path, edit, analysis, close, saved, reload }: Props) {
  const { message } = useSession()
  const action = useAction()
  const theory = analysis.hypotheses.find(t => t.id === edit.theoryId)
  const draftId = edit.target ? 'scene/' + edit.source?.id + '/' + edit.target.id : edit.theoryId ?? 'new'
  const draft = useDraft(path + '/' + edit.type + '/' + draftId, {
    expectedVersion: analysis.version,
    version: theory?.version,
    include: edit.type === 'theory',
    title: theory?.title ?? '', description: theory?.description ?? '',
    confidence: theory ? String(Number((theory.confidenceLevel * 100).toFixed(2))) : '50',
    status: theory?.status ?? 'DRAFT' as TheoryStatus,
    facts: theory?.facts ?? [] as Fact[],
    links: edit.type === 'link' ? [newLink(edit.source && key(edit.source), edit.target && key(edit.target))] : [],
  })
  const { data, update } = draft
  const stale = data.expectedVersion !== analysis.version || data.version !== theory?.version
  const warning = useRef<HTMLDivElement>(null)
  const previous = useRef(analysis)
  useEffect(() => {
    if (stale) warning.current?.scrollIntoView({ block: 'nearest' })
    else previous.current = analysis
  }, [stale, analysis])
  const added = analysis.subjects.filter(s => !previous.current.subjects.some(old => key(old.ref) === key(s.ref)))
  const title = theory ? 'Изменить гипотезу' : edit.type === 'link' ? 'Создать связь' : 'Новая гипотеза'

  async function save() {
    const refs = new Map(analysis.subjects.map(s => [key(s.ref), s.ref]))
    const relationships = data.links.map(link => {
      const source = refs.get(link.source)
      const target = refs.get(link.target)
      if (!source || !target || source === target) throw new Error('Для связи нужны два разных объекта дела.')
      return { source, target, relationshipType: link.relationshipType, importance: link.importance,
        confidence: fraction(link.confidence), factRole: data.include ? link.factRole : undefined }
    })
    const hypothesis = data.include ? {
      id: theory?.id, version: data.version, title: data.title, description: data.description,
      status: data.status, confidenceLevel: fraction(data.confidence), facts: data.facts,
    } : undefined
    try {
      const next = await api<Analysis>(path, 'POST', { expectedVersion: data.expectedVersion, relationships, hypothesis })
      draft.discard()
      message(theory ? 'Гипотеза обновлена' : data.include ? 'Черновик гипотезы сохранён' : 'Связи сохранены')
      saved(next, data.include ? next.hypotheses.find(t => t.id === theory?.id) ?? next.hypotheses.at(-1) : undefined)
    } catch (error) {
      if (error instanceof ApiError && error.code === 'GRAPH_CHANGED') reload()
      throw error
    }
  }

  return <Modal title={title} close={close} locked={action.busy} wide>
    <form onSubmit={event => { event.preventDefault(); action.run(save) }}>
      <FormBody busy={action.busy}>
        <DraftNotice draft={draft} />
        {edit.type === 'link' && <label className="check"><input type="checkbox" checked={data.include}
          onChange={event => update({ include: event.target.checked })} />Сохранить вместе с новой гипотезой</label>}
        {data.include && <>
          <label>Заголовок гипотезы
            <input maxLength={250} required value={data.title} onChange={event => update({ title: event.target.value })} />
          </label>
          <label>Обоснование
            <textarea maxLength={30000} rows={4} required value={data.description}
              onChange={event => update({ description: event.target.value })} />
          </label>
          <div className="two">
            <label>Уверенность в гипотезе, %
              <input required min={0} max={100} step="0.01" type="number" value={data.confidence}
                onChange={event => update({ confidence: event.target.value })} />
            </label>
            {theory && <label>Статус
              <select value={data.status} onChange={event => update({ status: event.target.value as TheoryStatus })}>
                <Choices options={theoryStates} />
              </select>
            </label>}
          </div>
          {analysis.relationships.length > 0 && <FactPicker analysis={analysis} facts={data.facts} change={facts => update({ facts })} />}
        </>}
        {data.links.map((item, i) => <LinkForm item={item} number={i + 1} key={i} subjects={analysis.subjects} theory={data.include}
          change={patch => update({ links: data.links.map((link, j) => i === j ? { ...link, ...patch } : link) })}
          remove={data.include || data.links.length > 1 ? () => update({ links: data.links.filter((_, n) => n !== i) }) : undefined} />)}
        {analysis.subjects.length > 1 && data.links.length < 200 &&
          <button type="button" className="link" onClick={() => update({ links: [...data.links, newLink()] })}>
            <Icon name="plus" />{data.links.length ? 'Ещё одна связь' : 'Добавить связь'}
          </button>}
        {stale ? <div className="stack conflict" role="alert" ref={warning}>
          <strong>Граф изменился с версии {data.expectedVersion} до {analysis.version}. Сверьте изменения.</strong>
          {added.length > 0 && <p>Новые объекты — {added.map(node => node.label).join(', ')}</p>}
          {theory && <div><b>{theory.title}</b><p className="prose">{theory.description}</p></div>}
          <details>
            <summary>Актуальные связи ({analysis.relationships.length})</summary>
            <EdgeList analysis={analysis} edges={analysis.relationships} facts={theory?.facts} />
          </details>
          <button type="button" onClick={() => {
            action.clear()
            update({ expectedVersion: analysis.version, version: theory?.version })
          }}>Продолжить с версией {analysis.version}</button>
        </div> : <Issue error={action.error} />}
      </FormBody>
      <div className="dialog-actions">
        <CancelEdit busy={action.busy} discard={draft.discard} close={close} />
        <button className="primary" disabled={action.busy || stale || (!data.include && !data.links.length)}>
          {action.busy ? 'Сохранение…' : !theory && data.include ? 'Сохранить черновик' : 'Сохранить'}
        </button>
      </div>
    </form>
  </Modal>
}
