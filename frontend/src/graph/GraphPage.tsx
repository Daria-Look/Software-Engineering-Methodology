import { useEffect, useRef, useState } from 'react'
import { EvidenceEditor } from '../evidence/Editor'
import { dateTime, detailPath, plural, query } from '../format'
import { useDebounced, useLoad, useTitle } from '../hooks'
import { PersonEditor } from '../materials/Editors'
import { nodeTypes, theoryStates } from '../model'
import type { Analysis, CaseDetail, Graph, NodeRef, Theory } from '../model'
import { useSession } from '../session'
import { Choices, Empty, Pager, Search, Status, Wait } from '../ui/common'
import { Icon } from '../ui/Icon'
import { Board } from './Board'
import { GraphEditor } from './GraphEditor'
import type { Edition } from './GraphEditor'
import { key, matches } from './layout'
import { EdgeList, percent } from './Links'
import { SceneMatches } from './SceneMatches'
import './graph.css'

type Tab = 'board' | 'theories' | 'links'
type Editor = Edition | { type: 'person' | 'evidence' }

function TheoryList({ base, analysis, target, revise }: {
  base: string; analysis: Analysis; target?: number; revise?: (id: number) => void
}) {
  const hypotheses = [...analysis.hypotheses].reverse()
  hypotheses.sort((a, b) => Number(b.id === target) - Number(a.id === target))
  if (!hypotheses.length) return <Empty title="Гипотез пока нет" />
  return <div className="stack">
    {hypotheses.map(theory => <article className="card panel stack" key={theory.id}>
      <div className="relation-head">
        <h2>{theory.title}</h2>
        {revise && <button onClick={() => revise(theory.id)}><Icon name="edit" />Изменить</button>}
      </div>
      <div className="case-meta">
        <Status code={theory.status}>{theoryStates[theory.status]}</Status>
        <span>Уверенность {percent(theory.confidenceLevel)}</span>
        <time className="muted">{dateTime(theory.createdAt)}</time>
      </div>
      <p className="prose">{theory.description}</p>
      {!!theory.facts.length && <EdgeList base={base} analysis={analysis} facts={theory.facts}
        edges={analysis.relationships.filter(edge => theory.facts.some(f => f.relationshipId === edge.id))} />}
    </article>)}
  </div>
}

function NodeMap({ graph, base, analysis, select, active, connect }: {
  graph: Graph; base: string; analysis: Analysis; active?: NodeRef; select: (ref: NodeRef) => void
  connect?: (ref: NodeRef, target?: NodeRef) => void
}) {
  const description = useRef<HTMLParagraphElement>(null)
  const current = graph.nodes.find(n => active && key(n.ref) === key(active)) ?? graph.nodes[0]
  if (!current) return <Empty title="Объекты не найдены" />
  const edges = analysis.relationships.filter(edge => matches(edge, current.ref))
  const membership = graph.nodes[0].ref.type === 'CASE' && graph.nodes.length <= 15
  return <>
    <div className="card diagram">
      <Board key={graph.nodes.map(n => key(n.ref)).join(',')} graph={graph} active={current}
        membership={membership} select={node => {
          select(node.ref)
          requestAnimationFrame(() => description.current?.scrollIntoView({ block: 'nearest' }))
        }} />
      <div className="legend">
        <span>Показано {graph.nodes.length} из {graph.total} · {plural(graph.relationships.length, ['связь', 'связи', 'связей'])}</span>
        {membership && <span className="dashed">Входит в дело</span>}
        <span className="solid">Связь</span>
      </div>
    </div>
    <div className="card panel stack node-detail" aria-live="polite">
      <div className="relation-head">
        <div><small>{nodeTypes[current.ref.type]}</small><h2>{current.label}</h2></div>
        <div className="actions">
          <a className="button" href={'#' + detailPath(base, current.ref)}>Открыть</a>
          {connect && <button onClick={() => connect(current.ref)}><Icon name="link" />Связать</button>}
        </div>
      </div>
      <p className="prose" ref={description}>{current.detail}</p>
      {!!edges.length && <EdgeList base={base} analysis={analysis} edges={edges} />}
      {connect && current.ref.type === 'EVIDENCE' && <SceneMatches key={analysis.version} base={base}
        evidenceId={current.ref.id} choose={target => connect(current.ref, target)} />}
    </div>
  </>
}

export function GraphPage({ file, theories, target, reloadCase }: {
  file: CaseDetail; theories: boolean; target?: number; reloadCase: () => void
}) {
  const { user } = useSession()
  const inspector = user.role === 'INSPECTOR'
  const writable = !inspector && file.summary.status !== 'CLOSED'
  const [tab, show] = useState<Tab>(theories ? 'theories' : 'board')
  const [panel, edit] = useState<Editor>()
  const [actionsOpen, toggleActions] = useState(false)
  const [active, select] = useState<NodeRef>()
  const [highlight, setHighlight] = useState(target)
  const [q, search] = useState('')
  const [type, filter] = useState('')
  const [page, change] = useState(0)
  const term = useDebounced(q.trim())
  const base = '/cases/' + file.summary.id
  const path = base + '/graph'
  const state = useLoad<Analysis>(base + '/hypotheses')
  const view = useLoad<Graph>(tab === 'board' && !inspector ? query(path, { q: term, type, page }) : null)
  const title = tab === 'board' ? 'Граф связей' : tab === 'links' ? 'Связи' : 'Гипотезы'
  useTitle(title)
  const analysis = state.data
  const graph = view.data
  const needsFilter = graph && graph.total > graph.limit && !type && !term
  const [pending, setPending] = useState(false)
  const reloadAnalysis = state.reload
  const reloadView = view.reload
  useEffect(() => {
    if (inspector) return
    const changed = (event: Event) => {
      const id = (event as CustomEvent<number | null>).detail
      if (id === null || id === file.summary.id) setPending(true)
    }
    window.addEventListener('casebook:graph', changed)
    return () => window.removeEventListener('casebook:graph', changed)
  }, [file.summary.id, inspector])
  useEffect(() => {
    if (!pending || panel) return
    const timer = setTimeout(() => {
      setPending(false)
      reloadCase()
      reloadAnalysis()
      reloadView()
    }, 250)
    return () => clearTimeout(timer)
  }, [pending, panel, reloadCase, reloadAnalysis, reloadView])
  if (!analysis) return <Wait state={state} />

  const canLink = writable && analysis.subjects.length > 1
  const close = () => edit(undefined)
  function open(editor: Editor) {
    toggleActions(false)
    edit(editor)
  }

  function reload() {
    setPending(false)
    reloadCase()
    state.reload()
    view.reload()
  }
  function saved(_: Analysis, theory?: Theory) {
    close()
    reload()
    if (theory) {
      setHighlight(theory.id)
      show('theories')
    }
  }
  function added(ref: NodeRef) {
    close()
    reload()
    change(0)
    filter(ref.type)
    search('')
    select(ref)
  }

  return <>
    <div className="graph-heading">
      <h1>{title}</h1>
      {writable && <>
        <button className="more-actions primary" aria-expanded={actionsOpen} aria-controls="graph-actions"
          onClick={() => toggleActions(!actionsOpen)}>
          Добавить<Icon name="down" size={16} />
        </button>
        <div className="actions" id="graph-actions">
          <button className="primary" onClick={() => open({ type: 'theory' })}>Новая гипотеза</button>
          {canLink && <button onClick={() => open({ type: 'link' })}>Создать связь</button>}
          {tab === 'board' && <>
            <button onClick={() => open({ type: 'person' })}>Добавить лицо</button>
            <button onClick={() => open({ type: 'evidence' })}>Добавить улику</button>
          </>}
        </div>
      </>}
    </div>
    {!inspector && <div className="graph-tools">
      <div className="tabs" role="group" aria-label="Анализ">
        <button aria-pressed={tab === 'board'} onClick={() => show('board')}>Граф</button>
        <button aria-pressed={tab === 'theories'} onClick={() => show('theories')}>Гипотезы<span>{analysis.hypotheses.length}</span></button>
        <button aria-pressed={tab === 'links'} onClick={() => show('links')}>Связи<span>{analysis.relationships.length}</span></button>
      </div>
      {tab === 'board' && <div className="graph-search">
        <Search value={q} label="Поиск по узлам" onChange={value => { search(value); change(0) }} />
        <select aria-label="Тип объекта" value={type} onChange={event => { filter(event.target.value); change(0) }}>
          <option value="">Все объекты</option><Choices options={nodeTypes} />
        </select>
      </div>}
    </div>}
    {tab === 'board' && <>
      {graph && graph.total > graph.limit && !needsFilter && <div className="graph-pages">
        <span>На графе не более {graph.limit} объектов. Уточните поиск или перейдите на другую страницу.</span>
        <Pager page={{ ...graph, size: graph.limit, items: graph.nodes }} onChange={change} />
      </div>}
      {graph && graph.version !== analysis.version && !state.loading && !view.loading && <div className="notice caution">
        Граф обновился. <button className="link" onClick={reload}>Показать изменения</button>
      </div>}
      {!graph ? <Wait state={view} /> : needsFilter ?
        <div className="notice caution" role="status">
          В деле {plural(graph.total, ['объект', 'объекта', 'объектов'])}. Граф вмещает до {graph.limit}.
          Выберите тип объекта или введите название в поиске.
        </div> : !graph.nodes.length && (type || q) ?
        <Empty title="Объекты не найдены">
          <button className="link" onClick={() => { search(''); filter(''); change(0) }}>Сбросить фильтры</button>
        </Empty> :
        <NodeMap base={base} graph={graph} analysis={analysis} active={active} select={select}
          connect={canLink ? (source, target) => edit({ type: 'link', source, target }) : undefined} />}
    </>}
    {tab === 'theories' && <TheoryList base={base} analysis={analysis} target={highlight}
      revise={writable ? theoryId => edit({ type: 'theory', theoryId }) : undefined} />}
    {tab === 'links' && (analysis.relationships.length ?
      <div className="card panel"><EdgeList base={base} analysis={analysis} edges={analysis.relationships} /></div> :
      <Empty title="Связей пока нет" />)}
    {panel?.type === 'person' && <PersonEditor path={base + '/materials/people'} close={close} done={id => added({ type: 'PERSON', id })} />}
    {panel?.type === 'evidence' && <EvidenceEditor parent={file.summary} close={close} reload={reload}
      saved={item => added({ type: 'EVIDENCE', id: item.id })} />}
    {panel && (panel.type === 'link' || panel.type === 'theory') &&
      <GraphEditor path={path} edit={panel} analysis={analysis} close={close} saved={saved} reload={reload} />}
  </>
}
