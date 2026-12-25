import { useState } from 'react'
import { coordinatesText, dateTime } from '../format'
import { go, useLoad } from '../hooks'
import type { CaseDetail, Materials } from '../model'
import { useSession } from '../session'
import { Empty, Modal, Search, Wait } from '../ui/common'
import { Icon } from '../ui/Icon'
import { Facts, PageTitle, RecordTable, RecordTitle } from '../ui/records'
import { InterviewEditor, PersonEditor, SceneEditor } from './Editors'

const sections = { people: 'Лица', scenes: 'Места', interviews: 'Опросы' }
const add = { people: 'Добавить лицо', scenes: 'Добавить место', interviews: 'Записать опрос' }

function percent(value: number | null) {
  return value == null ? 'Нет оценки' : value.toLocaleString('ru', { style: 'percent', maximumFractionDigits: 2 })
}

export function MaterialsPage({ file, section, selected }: { file: CaseDetail; section?: string; selected?: string }) {
  const { user } = useSession()
  const [editing, edit] = useState(false)
  const [q, search] = useState('')
  const base = '/cases/' + file.summary.id + '/materials'
  const state = useLoad<Materials>(base)
  const kind = section === 'scenes' || section === 'interviews' ? section : 'people'
  const path = base + '/' + kind
  const writable = user.role !== 'INSPECTOR' && file.summary.status !== 'CLOSED'
  const data = state.data
  if (!data) return <Wait state={state} />

  const people = new Map(data.people.map(p => [p.id, p.fullName]))
  const employee = (id: number) => file.members.find(m => m.id === id)?.fullName ?? 'Сотрудник № ' + id
  const term = q.trim().toLowerCase()
  const matches = (...parts: (string | null | undefined)[]) => parts.join(' ').toLowerCase().includes(term)
  const participants = data.people.filter(p => matches(p.fullName, p.roleInCase, p.alias, p.contacts, p.description))
  const scenes = data.scenes.filter(s => matches(s.address, s.description))
  const interviews = data.interviews.filter(i => matches(people.get(i.personId), i.transcript))
  const count = { people: participants.length, scenes: scenes.length, interviews: interviews.length }[kind]
  const person = kind === 'people' ? data.people.find(p => p.id === Number(selected)) : undefined
  const scene = kind === 'scenes' ? data.scenes.find(s => s.id === Number(selected)) : undefined
  const interview = kind === 'interviews' ? data.interviews.find(i => i.id === Number(selected)) : undefined
  const canInterview = kind !== 'interviews' || data.people.length > 0
  const item = person ?? scene ?? interview
  const close = () => go(path)
  const editor = { path, close: editing ? () => edit(false) : close, done(id: number) {
    edit(false)
    if (item) state.reload()
    else go(path + '/' + id)
  } }

  function view() {
    if (!selected) return null
    if (writable && (selected === 'new' || editing && item)) {
      if (kind === 'people') return <PersonEditor {...editor} person={person} />
      if (kind === 'scenes') return <SceneEditor {...editor} scene={scene} />
      if (data?.people.length) return <InterviewEditor {...editor} interview={interview} people={data.people} />
    }
    if (!item) return <Modal title="Запись недоступна" close={close}><div className="dialog-content">Проверьте ссылку и доступ к делу.</div></Modal>
    return <Modal title={person?.fullName ?? scene?.address ?? 'Протокол опроса'} close={close} wide>
      <div className="dialog-content stack">
        {person && <>
          <Facts rows={[[ 'Роль', person.roleInCase ], ['Псевдоним', person.alias], ['Контакты', person.contacts]]} />
          <p className="prose">{person.description}</p>
          {data?.interviews.filter(i => i.personId === person.id).map(i =>
            <a key={i.id} className="button" href={'#' + base + '/interviews/' + i.id}>Опрос от {dateTime(i.interviewedAt)}</a>)}
        </>}
        {scene && <>
          <Facts rows={[['Осмотр', scene.observedAt && dateTime(scene.observedAt)], ['Координаты', coordinatesText(scene.coordinates)]]} />
          <p className="prose">{scene.description}</p>
        </>}
        {interview && <>
          <a className="button" href={'#' + base + '/people/' + interview.personId}>{people.get(interview.personId)}</a>
          <Facts rows={[['Когда', dateTime(interview.interviewedAt)], ['Опросил', employee(interview.interviewerId)],
            ['Достоверность', percent(interview.credibility)]]} />
          <p className="prose">{interview.transcript}</p>
        </>}
      </div>
      <div className="dialog-actions">
        <a className="case-link push-left" href={'#/cases/' + file.summary.id}>Дело № {file.summary.number}</a>
        {writable && <button onClick={() => edit(true)}><Icon name="edit" />Изменить</button>}
      </div>
    </Modal>
  }

  return <>
    <PageTitle title="Материалы дела" caption={'Дело № ' + file.summary.number}>
      {writable && canInterview && <a className="button primary" href={'#' + path + '/new'}><Icon name="plus" />{add[kind]}</a>}
    </PageTitle>
    <div className="toolbar">
      <div className="tabs" role="group" aria-label="Материалы">
        {(Object.keys(sections) as (keyof Materials)[]).map(key =>
          <button key={key} aria-pressed={kind === key} onClick={() => go(base + '/' + key)}>
            {sections[key]}<span>{data[key].length}</span>
          </button>)}
      </div>
      <Search value={q} label="Поиск по записям" onChange={search} />
    </div>
    {!count ? <Empty title={term ? 'Ничего не найдено' : 'Записей пока нет'}>
      {!canInterview && writable && <a className="button" href={'#' + base + '/people/new'}>Добавить опрашиваемого</a>}
    </Empty> : kind === 'people' ? <RecordTable items={participants} label="Лица" columns={['Имя', 'Роль', 'Контакты']}
      render={p => [<RecordTitle href={path + '/' + p.id} subtitle={p.alias}>{p.fullName}</RecordTitle>,
        p.roleInCase, p.contacts || '—']} /> :
      kind === 'scenes' ? <RecordTable items={scenes} label="Места" columns={['Адрес', 'Осмотр', 'Координаты']}
        render={s => [<RecordTitle href={path + '/' + s.id}>{s.address}</RecordTitle>,
          s.observedAt ? dateTime(s.observedAt) : '—', coordinatesText(s.coordinates) || '—']} /> :
        <RecordTable items={interviews} label="Опросы" columns={['Опрошенный', 'Опросил', 'Достоверность']}
          render={i => [<RecordTitle href={path + '/' + i.id} subtitle={dateTime(i.interviewedAt)}>{people.get(i.personId)}</RecordTitle>,
            employee(i.interviewerId), percent(i.credibility)]} />}
    {view()}
  </>
}
