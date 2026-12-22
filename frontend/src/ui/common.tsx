import { useEffect, useId, useRef, useState } from 'react'
import type { ButtonHTMLAttributes, ReactNode } from 'react'
import { ApiError, download } from '../api'
import { Network } from '../account/Network'
import { byteSize, initials } from '../format'
import { useAction } from '../hooks'
import { useSession } from '../session'
import { priorities } from '../model'
import type { FileInfo, Page, Priority } from '../model'
import { Icon } from './Icon'
import type { IconName } from './Icon'

export function IconButton({ icon, label, size, className = '', ...props }: ButtonHTMLAttributes<HTMLButtonElement> & {
  icon: IconName; label: string; size?: number
}) {
  return <button type="button" className={'icon-button ' + className} aria-label={label} title={label} {...props}>
    <Icon name={icon} size={size} />
  </button>
}

export function Avatar({ name }: { name: string }) {
  return <span aria-hidden="true" className="avatar">{initials(name)}</span>
}

export function PriorityMark({ level, feminine = false }: { level: Priority; feminine?: boolean }) {
  const importance = { HIGH: 'Высокая', MEDIUM: 'Средняя', LOW: 'Низкая' }
  return <span className={'priority ' + level}><Icon name="flag" size={16} />
    {feminine ? importance[level] : priorities[level]}
  </span>
}

export function Status({ code, children }: { code: string; children: ReactNode }) {
  return <span className={'status ' + code}>{children}</span>
}

export function Brand({ href }: { href?: string }) {
  const text = <><img width="32" height="32" alt="" src="/casebook.svg" />Casebook Holmes</>
  return href ? <a className="brand" href={'#' + href}>{text}</a> : <span className="brand">{text}</span>
}

export function Loading({ label = 'Загрузка…' }: { label?: string }) {
  return <div className="loading" role="status"><span className="spinner" />{label}</div>
}

export function Issue({ error, retry }: { error?: Error | null; retry?: () => void }) {
  const alert = useRef<HTMLDivElement>(null)
  useEffect(() => {
    if (error && alert.current?.closest('dialog')) alert.current.scrollIntoView({ block: 'nearest' })
  }, [error])
  if (!error) return null
  const fields = error instanceof ApiError && error.code === 'VALIDATION'
    ? [...new Set(Object.values(error.details).map(String))] : []
  return <div className="notice problem" role="alert" ref={alert}>
    <Icon name="alert" />
    <div>{error.message}{fields.map(value => <div key={value}>{value}</div>)}</div>
    {retry && <button className="link" type="button" onClick={retry}>Повторить</button>}
  </div>
}

export function Wait({ state }: { state: { error?: Error; reload: () => void } }) {
  return state.error ? <Issue error={state.error} retry={state.reload} /> : <Loading />
}

export function Empty({ title, children }: { title: string; children?: ReactNode }) {
  return <div className="empty"><h3>{title}</h3>{children}</div>
}

export function Search({ label, value, onChange, maxLength }: {
  label: string; value: string; onChange: (q: string) => void; maxLength?: number
}) {
  return <div className="search">
    <Icon name="search" />
    <input type="search" maxLength={maxLength} aria-label={label} placeholder={label} value={value}
      onChange={event => onChange(event.target.value)} />
    {value && <IconButton label="Очистить поиск" icon="close" onClick={() => onChange('')} />}
  </div>
}

export function Pager({ page, onChange }: { page: Page<unknown>; onChange: (page: number) => void }) {
  const pages = Math.ceil(page.total / page.size)
  if (pages <= 1) return null
  return <nav className="pager" aria-label="Страницы">
    <IconButton icon="back" label="Предыдущая страница" disabled={!page.page} onClick={() => onChange(page.page - 1)} />
    <span>{page.page + 1} из {pages}</span>
    <IconButton icon="right" label="Следующая страница" disabled={page.page + 1 >= pages} onClick={() => onChange(page.page + 1)} />
  </nav>
}

export function Modal({ title, children, close, locked = false, wide = false }: {
  title: string; children: ReactNode; close: () => void; locked?: boolean; wide?: boolean
}) {
  const ref = useRef<HTMLDialogElement>(null)
  const { flash } = useSession()
  const [confirmation, setConfirmation] = useState(flash)
  const heading = useId()
  useEffect(() => {
    if (flash) setConfirmation(flash)
  }, [flash])
  useEffect(() => {
    const dialog = ref.current!
    dialog.showModal()
    return () => dialog.close()
  }, [])
  return <dialog ref={ref} aria-labelledby={heading} className={wide ? 'wide' : ''}
    onCancel={event => { event.preventDefault(); if (!locked) close() }}>
    <div className="dialog-top">
      <div className="dialog-heading">
        <h2 id={heading}>{title}</h2>
        <IconButton icon="close" label="Закрыть окно" disabled={locked} onClick={close} />
      </div>
      <Network />
      {confirmation && <div role="status" className="modal-success"><Icon name="check" />{confirmation}</div>}
    </div>
    {children}
  </dialog>
}

export function Breadcrumb({ items }: { items: [string, string?][] }) {
  return <nav className="crumb" aria-label="Навигация по разделам">
    {items.map(([name, path], i) => <span key={i}>{i > 0 && <Icon name="right" size={15} />}
      {path ? <a href={'#' + path}>{name}</a> : <span aria-current="page">{name}</span>}
    </span>)}
  </nav>
}

export function Attachments({ files, path }: { files: FileInfo[]; path: (id: number) => string }) {
  const action = useAction()
  const [active, setActive] = useState<number>()
  if (!files.length) return null
  return <div className="attachments">
    {files.map(file => <button key={file.id} className="file" type="button" disabled={action.busy}
      onClick={() => action.run(async () => { setActive(file.id); await download(path(file.id), file.name) })}>
      <Icon name="download" /><span>{file.name}</span>
      <small>{action.busy && file.id === active ? 'Скачивание…' : byteSize(file.size)}</small>
    </button>)}
    <Issue error={action.error} />
  </div>
}

export function Choices({ options }: { options: Record<string, string> }) {
  return Object.entries(options).map(([key, text]) => <option value={key} key={key}>{text}</option>)
}
