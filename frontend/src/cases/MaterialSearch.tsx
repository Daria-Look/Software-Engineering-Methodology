import { useState } from 'react'
import { detailPath, query } from '../format'
import { useLoad, useTitle } from '../hooks'
import { nodeTypes } from '../model'
import type { Account, Page } from '../model'
import { useSession } from '../session'
import { Breadcrumb, Empty, Pager, Search, Wait } from '../ui/common'
import { Icon } from '../ui/Icon'
import { PageTitle, RecordTable, RecordTitle } from '../ui/records'

const types = { ...nodeTypes, TASK: 'Задача', LAB: 'Экспертиза', MEMBER: 'Сотрудник', REPORT: 'Отчёт' }

interface Match {
  caseId: number
  caseNumber: string
  caseTitle: string
  kind: keyof typeof types
  id: number
  label: string
  excerpt: string
  related: boolean
}

function path(item: Match) {
  const base = '/cases/' + item.caseId
  if (item.kind === 'MEMBER') return base
  if (item.kind === 'REPORT') return base + '/reports'
  return detailPath(base, { type: item.kind, id: item.id })
}

const recent = new WeakMap<Account, { q: string; page: number }>()

export function SearchLink({ value, inline }: { value: string; inline?: boolean }) {
  const { user } = useSession()
  return <a className={inline ? 'link' : 'button'} href="#/cases/search"
    onClick={() => recent.set(user, { q: value.trim(), page: 0 })}>
    {inline ? 'Искать по материалам' : <><Icon name="search" />Найти в делах</>}
  </a>
}

export function MaterialSearch() {
  const { user } = useSession()
  useTitle('Поиск по материалам')
  const [filter, setFilter] = useState(recent.get(user) ?? { q: '', page: 0 })
  const [text, setText] = useState(filter.q)
  const state = useLoad<Page<Match>>(filter.q ? query('/cases/search', filter) : null)
  const results = state.data

  function find(q: string, page = 0) {
    recent.set(user, { q, page })
    setFilter({ q, page })
  }

  return <>
    <Breadcrumb items={[['Дела', '/cases'], ['Поиск']]} />
    <PageTitle title="Поиск по материалам" caption="Во всех делах, к которым у вас есть доступ" />
    <form className="toolbar material-search" role="search" onSubmit={event => {
      event.preventDefault()
      find(text.trim())
    }}>
      <Search label="Слово или фраза" maxLength={250} value={text} onChange={value => {
        setText(value)
        if (!value.trim()) find('')
      }} />
      <button className="primary" type="submit" disabled={!text.trim() || state.loading}>Найти</button>
    </form>
    {!filter.q ? <p>Введите имя, адрес, номер улики или фразу из показаний.</p> :
      !results ? <Wait state={state} /> : !results.total ?
        <Empty title="Совпадений нет">Попробуйте указать часть имени или адреса.</Empty> :
        <>
          <RecordTable items={results.items} label="Результаты поиска" columns={['Материал', 'Дело', 'Сведения']}
            rowKey={item => [item.caseId, item.kind, item.id].join('/')}
            render={item => [
              <RecordTitle href={path(item)} subtitle={types[item.kind]}>{item.label}</RecordTitle>,
              <span>{item.caseTitle}<small>№ {item.caseNumber}</small></span>,
              <span>{item.related && <strong>Связанный материал<br /></strong>}{item.excerpt}</span>,
            ]} />
          <div className="list-foot">
            <span>Найдено записей по запросу «{filter.q}» — {results.total}</span>
            <Pager page={results} onChange={page => find(filter.q, page)} />
          </div>
        </>}
  </>
}
