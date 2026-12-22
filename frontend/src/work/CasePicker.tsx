import { useState } from 'react'
import { query } from '../format'
import { useDebounced, useLoad } from '../hooks'
import type { Registry } from '../model'
import { Empty, Modal, Pager, Search, Wait } from '../ui/common'
import { Icon } from '../ui/Icon'
import './work.css'

export function CasePicker({ section, close }: { section: 'tasks' | 'labs'; close: () => void }) {
  const [q, search] = useState('')
  const [page, change] = useState(0)
  const term = useDebounced(q.trim())
  const state = useLoad<Registry>(query('/cases', { q: term, page, size: 10 }))
  const rows = state.data?.cases
  return <Modal title="Выберите дело" close={close}>
    <div className="dialog-content stack">
      <Search value={q} label="Название или номер дела" onChange={value => { search(value); change(0) }} />
      {!rows ? <Wait state={state} /> : !rows.total ? <Empty title="Дела не найдены" /> :
        <div className="picker">
          {rows.items.map(row => row.status === 'CLOSED' ?
            <div key={row.id}><span>{row.title}</span><small>Закрыто</small></div> :
            <a key={row.id} href={'#/cases/' + row.id + '/' + section + '/new'}>
              <span>{row.title}<small>№ {row.number}</small></span><Icon name="right" />
            </a>)}
          <Pager page={rows} onChange={change} />
        </div>}
    </div>
  </Modal>
}
