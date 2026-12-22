import { useState } from 'react'
import { api, download, fetchFile } from '../api'
import { byteSize, dateTime } from '../format'
import { useAction, useLoad } from '../hooks'
import type { CaseDetail, Report, ReportPreview } from '../model'
import { useSession } from '../session'
import { Empty, Issue, Wait } from '../ui/common'
import { Icon } from '../ui/Icon'
import { PageTitle } from '../ui/records'
import './reports.css'

function Preview({ data }: { data: ReportPreview }) {
  return <article className="sheet card">
    <div className="letterhead"><small>Предварительный просмотр</small><h2>{data.title}</h2></div>
    {data.sections.map((section, index) => <section key={index}>
      <h3>{section.heading}</h3>
      {section.paragraphs.map((text, i) => <p key={i}>{text}</p>)}
    </section>)}
  </article>
}

function Approved({ report, content }: { report: Report; content: string }) {
  if (report.file.name.endsWith('.txt')) return <article className="sheet card"><pre>{content}</pre></article>
  const document = new DOMParser().parseFromString(content, 'text/html')
  const paragraphs = [...document.querySelectorAll('body > h2, body > p')]
  return <article className="sheet card">
    <div className="letterhead">
      <small>Casebook Holmes</small><h2>{report.title}</h2>
      <small>{document.querySelector('header small:last-child')?.textContent}</small>
    </div>
    {paragraphs.map((node, i) => node.tagName === 'H2' ? <h3 key={i}>{node.textContent}</h3> : <p key={i}>{node.textContent}</p>)}
  </article>
}

export function Reports({ file }: { file: CaseDetail }) {
  const { user } = useSession()
  const path = '/cases/' + file.summary.id + '/reports'
  const state = useLoad<Report[]>(path)
  const action = useAction()
  const [template, choose] = useState('SECTIONS')
  const [format, setFormat] = useState('HTML')
  const [preview, show] = useState<ReportPreview>()
  const [pending, confirm] = useState(false)
  const [approved, open] = useState<{ report: Report; content: string }>()
  const options = { template, format }

  function reset() {
    show(undefined)
    open(undefined)
    confirm(false)
    action.clear()
  }

  async function prepare() {
    reset()
    show(await api<ReportPreview>(path + '/preview', 'POST', options))
  }

  async function view(report: Report) {
    const blob = await fetchFile(path + '/' + report.id + '/file')
    open({ report, content: await blob.text() })
    show(undefined)
    window.scrollTo({ top: 0 })
  }

  async function approve() {
    if (!preview) return
    const report = await api<Report>(path, 'POST', { options, fingerprint: preview.fingerprint, confirmPending: pending })
    show(undefined)
    state.reload()
    await view(report)
  }

  const outdated = action.issue?.code === 'PREVIEW_CHANGED'
  const needsConfirmation = preview && preview.openLabs.length > 0
  return <>
    <PageTitle title="Итоговый отчёт" caption={'Дело № ' + file.summary.number}>
      {approved && <button onClick={reset}><Icon name="plus" />Новый отчёт</button>}
    </PageTitle>
    <div className="report-layout">
      <div className="stack report-controls">
        {!approved ? <div className="card panel stack">
          <h2>Параметры</h2>
          <fieldset disabled={action.busy} className="stack">
            <label>Шаблон
              <select value={template} onChange={event => { reset(); choose(event.target.value) }}>
                <option value="SECTIONS">По разделам</option><option value="CHRONOLOGY">Хронология событий</option>
              </select>
            </label>
            <label>Формат файла
              <select value={format} onChange={event => { reset(); setFormat(event.target.value) }}>
                <option value="HTML">HTML для печати</option><option value="TXT">Обычный текст (TXT)</option>
              </select>
            </label>
            {user.role === 'INSPECTOR' && file.summary.status !== 'CLOSED' &&
              <small>Гипотезы войдут в отчёт после закрытия дела.</small>}
            <button className={preview && !outdated ? '' : 'primary'} onClick={() => action.run(prepare)}>
              {preview ? 'Обновить предпросмотр' : 'Сформировать отчёт'}
            </button>
            {needsConfirmation && <>
              <div className="notice caution">
                {preview.openLabs.length === 1
                  ? 'По запросу ' + preview.openLabs[0] + ' ещё нет заключения.'
                  : 'По запросам ' + preview.openLabs.join(', ') + ' ещё нет заключений.'}
              </div>
              <label className="check"><input type="checkbox" checked={pending} onChange={event => confirm(event.target.checked)} />
                {preview.openLabs.length === 1 ? 'Утвердить без заключения' : 'Утвердить без этих заключений'}
              </label>
            </>}
            {preview && <button className="primary" onClick={() => action.run(approve)} disabled={outdated || needsConfirmation && !pending}>
              <Icon name="check" />Утвердить отчёт
            </button>}
          </fieldset>
        </div> : <div className="card panel stack">
          <h2>Отчёт № {approved.report.number}</h2>
          <p className="report-approval" role="status">
            <Icon name="check" />Утверждён {dateTime(approved.report.approvedAt)}<br />{approved.report.author}
          </p>
          <button className="primary" disabled={action.busy} onClick={() => action.run(() =>
            download(path + '/' + approved.report.id + '/file', approved.report.file.name))}>
            <Icon name="download" />Скачать отчёт
          </button>
          <button onClick={() => window.print()}><Icon name="print" />Печать или PDF</button>
          <div className="checksum"><small>SHA-256</small><code>{approved.report.file.sha256}</code></div>
        </div>}
        {action.busy && <div role="status" className="notice"><span className="spinner" />Обработка отчёта…</div>}
        <Issue error={action.error} />
        <div className="card panel">
          <h3>Утверждённые отчёты</h3>
          {!state.data ? <Wait state={state} /> : !state.data.length ? <p className="muted">Отчётов пока нет.</p> :
            <div className="picker">{state.data.map(report => <button key={report.id} className="saved-report"
              disabled={action.busy} onClick={() => action.run(() => view(report))}>
              <span>{report.file.name}<small>{dateTime(report.approvedAt)} · {byteSize(report.file.size)}</small></span>
              <Icon name="right" />
            </button>)}</div>}
        </div>
      </div>
      {approved ? <Approved {...approved} /> : preview ? <Preview data={preview} /> :
        <div className="card report-empty"><Empty title={file.summary.title}>
          Выберите параметры и сформируйте отчёт для проверки.
        </Empty></div>}
    </div>
  </>
}
