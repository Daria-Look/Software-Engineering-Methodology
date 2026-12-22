import { useEffect, useState } from 'react'
import { api, stream } from '../api'
import { dateTime, home, query } from '../format'
import { go, useAction, useLoad } from '../hooks'
import type { Account, Inbox, Notice, Role } from '../model'
import { useSession } from '../session'
import { Empty, Issue, Modal, Pager, Wait } from '../ui/common'
import { Icon } from '../ui/Icon'

function destination(item: Notice, role: Role) {
  if (item.objectType === 'TASK') return '/tasks/' + item.objectId
  if (item.objectType === 'LAB') return '/labs/' + item.objectId
  if (item.objectType === 'LAB_TASK') return '/labs'
  if (item.objectType === 'REPORT') return '/cases/' + item.caseId + '/reports'
  if (item.caseId && (home(role) === '/cases' || role === 'AGENT')) return '/cases/' + item.caseId
  return home(role)
}

export function Notifications() {
  const { user, setUser } = useSession()
  const [open, setOpen] = useState(false)
  const [page, setPage] = useState(0)
  const action = useAction()
  const state = useLoad<Inbox>('/notifications?page=' + page)
  const { data, reload } = state
  const account = useLoad<Account>(data && data.accountVersion > user.version ? '/auth/me' : null)
  const unread = data?.unread || 0
  useEffect(() => {
    if (account.data && account.data.version > user.version) setUser(account.data)
  }, [account.data, user.version, setUser])
  useEffect(() => {
    const controller = new AbortController()
    stream(controller.signal, reload)
    window.addEventListener('online', reload)
    return () => { controller.abort(); window.removeEventListener('online', reload) }
  }, [reload])

  async function mark(item?: Notice) {
    if (!item?.readAt) {
      await api(query('/notifications/read', { id: item?.id }), 'PUT')
      reload()
    }
    if (item) {
      go(destination(item, user.role))
      setOpen(false)
    }
  }

  return <>
    <button className="icon-button bell" aria-label={'Уведомления, непрочитанных ' + unread} title="Уведомления"
      onClick={() => { setOpen(true); setPage(0); action.clear(); reload() }}>
      <Icon name="bell" size={24} />{unread > 0 && <span>{unread > 99 ? '99+' : unread}</span>}
    </button>
    {open && <Modal title="Уведомления" close={() => setOpen(false)} locked={action.busy}>
      <div className="dialog-content inbox">
        <Issue error={action.error} />
        <Issue error={account.error} retry={account.reload} />
        {!data ? <Wait state={state} /> : <>
          {unread > 0 && <button className="link" disabled={action.busy} onClick={() => action.run(() => mark())}>
            Прочитать все
          </button>}
          {!data.notifications.total && <Empty title="Уведомлений пока нет" />}
          {data.notifications.items.map(item => <button key={item.id} disabled={action.busy}
            className={item.readAt ? 'notification' : 'notification unread'} onClick={() => action.run(() => mark(item))}>
            <span>{item.message}<small>{dateTime(item.createdAt)}</small></span><Icon name="right" size={16} />
          </button>)}
          <Pager page={data.notifications} onChange={setPage} />
        </>}
      </div>
    </Modal>}
  </>
}
