import type { ReactNode } from 'react'
import { Icon } from './Icon'
import './records.css'

export function RecordTable<T extends { id: number }>({ items, columns, render, label }: {
  items: T[]; columns: string[]; render: (item: T) => ReactNode[]; label: string
}) {
  return <div className="card records">
    <table aria-label={label}>
      <thead><tr>{columns.map(title => <th key={title} scope="col">{title}</th>)}<th aria-hidden="true" /></tr></thead>
      <tbody>{items.map(item => <tr key={item.id}>
        {render(item).map((value, i) => <td key={columns[i]} data-label={columns[i]}>{value}</td>)}
        <td aria-hidden="true"><Icon name="right" size={17} /></td>
      </tr>)}</tbody>
    </table>
  </div>
}

export function RecordTitle({ children, href, subtitle }: {
  children: ReactNode; href: string; subtitle?: ReactNode
}) {
  return <><a href={'#' + href}>{children}</a>{subtitle && <small>{subtitle}</small>}</>
}

export function Facts({ rows }: { rows: [string, ReactNode][] }) {
  return <dl className="facts">{rows.map(([name, text]) => text != null && text !== '' &&
    <div key={name}><dt>{name}</dt><dd>{text}</dd></div>)}</dl>
}

export function PageTitle({ title, overline, children }: { title: string; overline?: string; children?: ReactNode }) {
  return <div className="page-title">
    <div>{overline && <div className="eyebrow">{overline}</div>}<h1>{title}</h1></div>
    {children && <div className="actions">{children}</div>}
  </div>
}
