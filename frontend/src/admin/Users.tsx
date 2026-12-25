import { useState } from 'react'
import { api } from '../api'
import { home, query } from '../format'
import { go, useAction, useDebounced, useLoad, useTitle } from '../hooks'
import { roles } from '../model'
import type { CaseOption, Page, UserDetails, UserRow } from '../model'
import { useSession } from '../session'
import { Avatar, Choices, Empty, Issue, Modal, Pager, Search, Status, Wait } from '../ui/common'
import { Icon } from '../ui/Icon'
import { Facts, PageTitle, RecordTable, RecordTitle } from '../ui/records'
import { AccountEditor } from './AccountEditor'

const states = { ACTIVE: 'Активна', BLOCKED: 'Заблокирована' }
const first = { q: '', role: '', status: '', page: 0 }
const path = '/admin/users'

function UserCard({ id, close, reload }: { id?: number; close: () => void; reload: () => void }) {
  const { user, message } = useSession()
  const state = useLoad<UserDetails>(id ? path + '/' + id : null)
  const directory = useLoad<CaseOption[]>('/admin/cases')
  const [panel, show] = useState<'view' | 'access' | 'block'>('view')
  const action = useAction()
  const details = state.data
  const account = details?.user

  function saved(next: UserDetails) {
    if (!id) go('/users/' + next.user.id)
    else {
      state.reload()
      show('view')
      reload()
    }
  }

  async function block() {
    if (!account) return
    await api(query(path + '/' + account.id, { version: account.version }), 'DELETE')
    message('Учётная запись заблокирована')
    close()
  }

  if (!directory.data || id && !details) return <Modal title="Учётная запись" close={close}>
    <div className="dialog-content">{!directory.data ? <Wait state={directory} /> : <Wait state={state} />}</div>
  </Modal>
  if (!account || !details || panel === 'access') return <AccountEditor account={details} cases={directory.data}
    close={account ? () => show('view') : close} saved={saved} />

  if (panel === 'block') return <Modal title="Заблокировать пользователя?" close={() => show('view')} locked={action.busy}>
    <div className="dialog-content stack">
      <strong>{account.fullName} ({account.login})</strong>
      <p>Открытые сеансы завершатся. Пользователь больше не сможет войти. Его записи в делах и журнале сохранятся.</p>
      <Issue error={action.error} />
    </div>
    <div className="dialog-actions">
      <button onClick={() => show('view')} disabled={action.busy}>Отмена</button>
      <button className="danger" onClick={() => action.run(block)} disabled={action.busy}>Заблокировать</button>
    </div>
  </Modal>

  const grants = directory.data.filter(item => details.caseIds.includes(item.id))
  return <Modal title={account.fullName} close={close} wide>
    <div className="dialog-content stack">
      <div className="work-title">
        <span className="identity"><Avatar name={account.fullName} />{account.login}</span>
        <Status code={account.status}>{states[account.status]}</Status>
      </div>
      <Facts rows={[[ 'Номер сотрудника', account.id ], ['Роль', roles[account.role]],
        ['Должность', details.jobTitle], ['Адрес офиса', details.officeAddress]]} />
      {account.role !== 'ADMIN' && account.status === 'ACTIVE' && <section className="detail-block">
        <h3>Доступ к делам</h3>
        {!grants.length && <small>Допусков нет</small>}
        {grants.map(item => <p key={item.id}>№ {item.number} «{item.title}»</p>)}
      </section>}
    </div>
    <div className="dialog-actions">
      <a className="button push-left" href={'#/audit/' + account.id}>Журнал</a>
      {account.id !== user.id && account.status === 'ACTIVE' && <>
        <button className="danger" onClick={() => show('block')}><Icon name="lock" />Заблокировать</button>
        <button className="primary" onClick={() => show('access')}>Изменить права</button>
      </>}
    </div>
  </Modal>
}

export function Users({ selected }: { selected?: string }) {
  const { user } = useSession()
  const [values, set] = useState(first)
  const term = useDebounced(values.q.trim())
  const state = useLoad<Page<UserRow>>(query(path, { ...values, q: term }))
  const rows = state.data
  useTitle('Пользователи')

  function filter(change: Partial<typeof first>) {
    set({ ...values, page: 0, ...change })
  }

  return <>
    <PageTitle title="Пользователи">
      <a className="button primary" href="#/users/new"><Icon name="plus" />Добавить пользователя</a>
    </PageTitle>
    <div className="toolbar">
      <Search value={values.q} label="Имя или логин" onChange={q => filter({ q })} />
      <select aria-label="Роль" value={values.role} onChange={event => filter({ role: event.target.value })}>
        <option value="">Все роли</option><Choices options={roles} />
      </select>
      <select aria-label="Статус" value={values.status} onChange={event => filter({ status: event.target.value })}>
        <option value="">Все записи</option><Choices options={states} />
      </select>
    </div>
    {!rows ? <Wait state={state} /> : !rows.items.length ?
      <Empty title="Пользователи не найдены"><button className="link" onClick={() => filter(first)}>Сбросить фильтры</button></Empty> :
      <RecordTable label="Пользователи" items={rows.items} columns={['Сотрудник', 'Логин', 'Роль', 'Учётная запись']}
        render={row => [
          <RecordTitle href={'/users/' + row.id} subtitle={'№ ' + row.id}>{row.fullName}</RecordTitle>,
          <span className="number">{row.login}</span>, roles[row.role],
          <Status code={row.status}>{states[row.status]}</Status>,
        ]} />}
    {rows && <div className="list-foot"><span>Всего записей {rows.total}</span>
      <Pager page={rows} onChange={page => filter({ page })} /></div>}
    {selected && <UserCard key={selected} id={selected === 'new' ? undefined : Number(selected)}
      close={() => go(home(user.role))} reload={state.reload} />}
  </>
}
