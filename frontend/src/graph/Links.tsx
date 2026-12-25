import { useState } from 'react'
import { detailPath } from '../format'
import { nodeTypes } from '../model'
import type { Analysis, Edge, Fact, FactRole, NodeRef, Priority, Subject } from '../model'
import { Choices, IconButton, PriorityMark, Search } from '../ui/common'
import { key, nameOf } from './layout'

export const roles = { SUPPORTS: 'Подтверждает', REFUTES: 'Опровергает' }

export function percent(n: number) {
  return n.toLocaleString('ru', { style: 'percent', maximumFractionDigits: 2 })
}

export function EdgeList({ analysis, edges, facts, base }: {
  analysis: Analysis; edges: Edge[]; facts?: Fact[]; base?: string
}) {
  const name = nameOf(analysis.subjects)
  function subject(ref: NodeRef) {
    return base ? <a href={'#' + detailPath(base, ref)}>{name(ref)}</a> : <strong>{name(ref)}</strong>
  }
  return <ul className="relations">
    {edges.map(edge => {
      const role = facts?.find(fact => fact.relationshipId === edge.id)?.role
      return <li key={edge.id}>
        <div className="relation-path">{subject(edge.source)} <span>{edge.relationshipType}</span> {subject(edge.target)}</div>
        <div className="relation-meta">
          {role && <b className={role}>{roles[role]}</b>}
          <span>Уверенность {percent(edge.confidence)}</span><PriorityMark level={edge.importance} feminine />
        </div>
      </li>
    })}
  </ul>
}

export interface LinkInput {
  source: string; target: string; relationshipType: string; importance: Priority; confidence: string; factRole: FactRole
}

export function newLink(source = '', target = ''): LinkInput {
  return {
    source, target, relationshipType: target ? 'Место обнаружения' : '',
    importance: 'MEDIUM', confidence: target ? '' : '100', factRole: 'SUPPORTS',
  }
}

export function LinkForm({ item, number, change, remove, subjects, theory }: {
  item: LinkInput; number: number; change: (input: Partial<LinkInput>) => void
  remove?: () => void; subjects: Subject[]; theory: boolean
}) {
  const options = subjects.map(({ ref, label }) => <option key={key(ref)} value={key(ref)}>{nodeTypes[ref.type]} «{label}»</option>)
  return <fieldset className="stack relation-form">
    {remove && <div className="relation-head"><h3>Связь {number}</h3>
      <IconButton icon="close" label={'Убрать связь ' + number} onClick={remove} />
    </div>}
    <div className="two">
      <label>Откуда
        <select required value={item.source} onChange={event => change({ source: event.target.value })}>
          <option value="">Выберите объект</option>{options}
        </select>
      </label>
      <label>Куда
        <select required value={item.target} onChange={event => change({ target: event.target.value })}>
          <option value="">Выберите объект</option>{options}
        </select>
      </label>
    </div>
    <label>Связь
      <input required value={item.relationshipType} maxLength={80} placeholder="Например, владеет"
        onChange={event => change({ relationshipType: event.target.value })} />
    </label>
    <div className="two">
      <label>Важность
        <select value={item.importance} onChange={event => change({ importance: event.target.value as Priority })}>
          <Choices options={{ HIGH: 'Высокая', MEDIUM: 'Средняя', LOW: 'Низкая' }} />
        </select>
      </label>
      <label>Уверенность в связи, %
        <input required type="number" step="0.01" min={0} max={100} value={item.confidence}
          onChange={event => change({ confidence: event.target.value })} />
      </label>
    </div>
    {theory && <label>Отношение к гипотезе
      <select value={item.factRole} onChange={event => change({ factRole: event.target.value as FactRole })}>
        <Choices options={roles} />
      </select>
    </label>}
  </fieldset>
}

export function FactPicker({ analysis, facts, change }: {
  analysis: Analysis; facts: Fact[]; change: (next: Fact[]) => void
}) {
  const [q, search] = useState('')
  const name = nameOf(analysis.subjects)

  function set(relationshipId: number, role: FactRole | '') {
    const next = facts.filter(f => f.relationshipId !== relationshipId)
    if (role) next.push({ relationshipId, role })
    change(next)
  }

  return <fieldset className="fact-picker">
    <legend>Связи в обосновании ({facts.length})</legend>
    {analysis.relationships.length > 6 && <Search label="Найти связь" value={q} onChange={search} />}
    <div className="fact-options">
      {analysis.relationships.map(edge => {
        const label = '«' + name(edge.source) + '» (' + edge.relationshipType + ') «' + name(edge.target) + '»'
        if (!label.toLowerCase().includes(q.trim().toLowerCase())) return null
        return <label className="fact-option" key={edge.id}>
          <span>{label}</span>
          <select value={facts.find(f => f.relationshipId === edge.id)?.role ?? ''}
            onChange={event => set(edge.id, event.target.value as FactRole | '')}>
            <option value="">Не учитывать</option><Choices options={roles} />
          </select>
        </label>
      })}
    </div>
  </fieldset>
}
