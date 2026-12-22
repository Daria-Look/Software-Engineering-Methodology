import { useState } from 'react'
import { caseDate, query } from '../format'
import { useDebounced, useLoad, useTitle } from '../hooks'
import { caseStates, priorities } from '../model'
import type { CaseRow, Employee, Registry } from '../model'
import { useSession } from '../session'
import { Avatar, Choices, Empty, Pager, PriorityMark, Search, Status, Wait } from '../ui/common'
import { Icon } from '../ui/Icon'
import { CaseEditor } from './CaseEditor'
import { SearchLink } from './MaterialSearch'
import { categories, Stamp } from './Stamp'
import './cases.css'

function CaseList({ rows }: { rows: CaseRow[] }) {
  return <table className="registry">
    <thead><tr>
      <th>Название дела</th><th>Приоритет</th><th>Статус</th><th>Ответственный</th><th>Открыто</th><th aria-hidden="true" />
    </tr></thead>
    <tbody>{rows.map(item => <tr key={item.id}>
      <td><div className="subject">
        <Stamp icon={categories.get(item.category) ?? 'folder'} label={item.category} />
        <div><a href={'#/cases/' + item.id}>{item.title}</a><small className="number">№ {item.number}</small></div>
      </div></td>
      <td><PriorityMark level={item.priority} /></td>
      <td><Status code={item.status}>{caseStates[item.status]}</Status></td>
      <td><div className="identity"><Avatar name={item.responsible.fullName} />{item.responsible.fullName}</div></td>
      <td><time>{caseDate(item.openedAt)}</time></td>
      <td aria-hidden="true"><Icon name="right" size={17} /></td>
    </tr>)}</tbody>
  </table>
}

const defaults = { q: '', owner: '', priority: '', status: '', page: 0 }
const lastFilter = new Map<number, typeof defaults>()

export function Investigations() {
  const { user } = useSession()
  useTitle('Расследования')
  const [values, set] = useState(lastFilter.get(user.id) ?? defaults)
  const { priority, owner, status, q } = values
  const filterCount = Number(!!priority) + Number(!!owner)
  const [filters, expand] = useState(filterCount > 0)
  const [create, open] = useState(false)
  const term = useDebounced(q.trim())
  const state = useLoad<Registry>(query('/cases', { ...values, q: term }))
  const owners = useLoad<Employee[]>(filters ? '/cases/owners' : null)
  const { data } = state
  const results = data?.cases

  function filter(change: Partial<typeof defaults>) {
    const next = { ...values, page: 0, ...change }
    lastFilter.set(user.id, next)
    set(next)
  }

  return <>
    <div className="register-head">
      <div className="panorama" aria-hidden="true" />
      <div className="wrap">
        <h1>Расследования</h1>
        <div className="actions">
          {user.role !== 'ASSISTANT' && <button className="primary" onClick={() => open(true)}>
            <Icon name="plus" />Новое дело
          </button>}
          <SearchLink value={q} />
        </div>
      </div>
    </div>
    <div className="wrap page">
      <div className="registry-tools">
        <div className="tabs" role="group" aria-label="Статус дела">
          {Object.entries({ '': 'Все дела', ...caseStates }).map(([code, title]) =>
            <button key={code} aria-pressed={status === code} onClick={() => filter({ status: code })}>
              {title}<span>{data ? code ? data.totals[code as CaseRow['status']] ?? 0 :
                Object.values(data.totals).reduce((sum, n) => sum + n, 0) : '…'}</span>
            </button>)}
        </div>
        <div className="search-tools">
          <Search label="Название или номер дела" maxLength={250} value={q} onChange={q => filter({ q })} />
          <button aria-expanded={filters} aria-label="Фильтры" onClick={() => expand(!filters)}>
            <Icon name="filter" /><span>Фильтры</span>{filterCount || ''}
          </button>
        </div>
      </div>
      {filters && <div className="filter-row">
        <label>Приоритет
          <select value={priority} onChange={event => filter({ priority: event.target.value })}>
            <option value="">Любой</option><Choices options={priorities} />
          </select>
        </label>
        <label>Ответственный
          <select value={owner} onChange={event => filter({ owner: event.target.value })}>
            <option value="">Все сотрудники</option>
            {owners.data?.map(item => <option key={item.id} value={item.id}>{item.fullName}</option>)}
          </select>
        </label>
        <button className="link" onClick={() => filter(defaults)}>Сбросить всё</button>
        {owners.error && <Wait state={owners} />}
      </div>}
      {!results ? <Wait state={state} /> : results.items.length ? <>
        <div className="card table-frame"><CaseList rows={results.items} /></div>
        <div className="list-foot">
          <span>Показано дел {results.items.length} из {results.total}</span>
          <Pager page={results} onChange={page => filter({ page })} />
        </div>
      </> : q || status || filterCount || values.page ?
        <Empty title="Дел по этим условиям нет">
          <div className="actions registry-options">
            {q.trim() && <SearchLink value={q} inline />}
            <button className="link" onClick={() => filter(defaults)}>Очистить поиск и фильтры</button>
          </div>
        </Empty> :
        <Empty title="Дел пока нет">{user.role === 'ASSISTANT' ?
          'Здесь появятся дела, к которым вам откроют доступ.' : 'Чтобы начать расследование, создайте дело.'}</Empty>}
    </div>
    {create && <CaseEditor close={() => open(false)} />}
  </>
}
