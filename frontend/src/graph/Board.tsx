import { usePinch } from '@use-gesture/react'
import { useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react'
import type { KeyboardEvent, PointerEvent } from 'react'
import { nodeTypes } from '../model'
import type { Graph, GraphNode, NodeType } from '../model'
import { IconButton } from '../ui/common'
import { Icon } from '../ui/Icon'
import type { IconName } from '../ui/Icon'
import { clipLine, fit, initialView, key, layout, matches, nodeHeight, nodeWidth, wire, zoom } from './layout'
import type { Camera, Point } from './layout'

const icons: Record<NodeType, IconName> = {
  CASE: 'folder', EVIDENCE: 'search', PERSON: 'user', LOCATION: 'pin', INTERVIEW: 'notes', HYPOTHESIS: 'graph',
  TASK: 'tasks', LAB: 'lab',
}
type Drag = { pointer: number; index: number; start: Point; origin: Point }
const arrows: Record<string, Point> = {
  ArrowLeft: { x: -1, y: 0 }, ArrowRight: { x: 1, y: 0 }, ArrowUp: { x: 0, y: -1 }, ArrowDown: { x: 0, y: 1 },
}

export function Board({ graph, active, membership, select }: {
  graph: Graph; active: GraphNode; membership: boolean; select: (node: GraphNode) => void
}) {
  const stage = useRef<HTMLDivElement>(null)
  const drag = useRef<Drag | null>(null)
  const dragged = useRef(false)
  const arranged = useRef(false)
  const [points, setPoints] = useState(() => layout(graph.nodes.length))
  const [view, setView] = useState<Camera>({ scale: 1, x: 0, y: 0 })
  const [moving, setMoving] = useState(false)
  const paths = useMemo(() => {
    const positions = new Map(graph.nodes.map((node, i) => [key(node.ref), points[i]]))
    return graph.relationships.map(edge => wire(positions.get(key(edge.source))!, positions.get(key(edge.target))!, points))
  }, [graph, points])
  function overview() {
    const { clientWidth, clientHeight } = stage.current!
    return fit(points, clientWidth, clientHeight)
  }

  function arrange() {
    const { clientWidth, clientHeight } = stage.current!
    if (!clientWidth || !clientHeight) return
    const places = layout(graph.nodes.length, clientWidth < 610)
    arranged.current = false
    setPoints(places)
    setView(initialView(places, clientWidth, clientHeight))
  }

  useLayoutEffect(() => {
    const element = stage.current!
    let previousWidth = 0
    let previousHeight = 0
    const observer = new ResizeObserver(() => {
      if (!element.clientWidth || (element.clientWidth === previousWidth && element.clientHeight === previousHeight)) return
      previousWidth = element.clientWidth
      previousHeight = element.clientHeight
      if (!arranged.current) arrange()
    })
    observer.observe(element)
    return () => observer.disconnect()
  }, [graph.nodes.length])

  usePinch(({ first, origin: [x, y], offset: [scale], memo }) => {
    const rect = stage.current!.getBoundingClientRect()
    const focus = { x: x - rect.x - rect.width / 2, y: y - rect.y - rect.height / 2 }
    if (first) {
      end()
      dragged.current = true
    }
    const start: { view: Camera; at: Point } = first ? { view, at: focus } : memo
    const camera = zoom(start.view, scale / start.view.scale, start.at)
    setView({ ...camera, x: camera.x + focus.x - start.at.x, y: camera.y + focus.y - start.at.y })
    return start
  }, {
    target: stage, from: () => [view.scale, 0], pinchOnWheel: false,
    scaleBounds: { min: .06, max: 2 },
  })

  useEffect(() => {
    const element = stage.current!
    function wheel(event: WheelEvent) {
      event.preventDefault()
      const rect = element.getBoundingClientRect()
      const x = event.clientX - rect.x - rect.width / 2
      const y = event.clientY - rect.y - rect.height / 2
      setView(view => zoom(view, event.deltaY > 0 ? 1 / 1.15 : 1.15, { x, y }))
    }
    element.addEventListener('wheel', wheel, { passive: false })
    return () => element.removeEventListener('wheel', wheel)
  }, [])

  function panStart(event: PointerEvent<HTMLDivElement>) {
    if (event.button !== 0 || !event.isPrimary) return
    dragged.current = false
    const node = (event.target as Element).closest<HTMLElement>('[data-index]')
    const index = Number(node?.dataset.index ?? -1)
    drag.current = {
      pointer: event.pointerId, index, start: { x: event.clientX, y: event.clientY },
      origin: index < 0 ? view : points[index],
    }
    const handle = node ?? event.currentTarget
    handle.setPointerCapture(event.pointerId)
    setMoving(true)
  }

  function panMove(event: PointerEvent<HTMLDivElement>) {
    const current = drag.current
    if (!current || current.pointer !== event.pointerId) return
    const dx = event.clientX - current.start.x
    const dy = event.clientY - current.start.y
    if (!dragged.current && dx ** 2 + dy ** 2 < 16) return
    dragged.current = true
    if (current.index < 0) setView({ ...view, x: current.origin.x + dx, y: current.origin.y + dy })
    else move(current.index, { x: current.origin.x + dx / view.scale, y: current.origin.y + dy / view.scale })
  }

  function end() {
    drag.current = null
    setMoving(false)
  }

  function move(index: number, position: Point) {
    arranged.current = true
    setPoints(list => list.map((p, i) => index === i ? position : p))
  }

  function keyboard(event: KeyboardEvent<HTMLDivElement>) {
    const index = Number((event.target as HTMLElement).dataset.index ?? -1)
    const direction = arrows[event.key]
    if (direction) {
      if (event.shiftKey && index >= 0) {
        move(index, { x: points[index].x + direction.x * 22, y: points[index].y + direction.y * 22 })
      } else setView({ ...view, x: view.x - 50 * direction.x, y: view.y - 50 * direction.y })
    } else if (['+', '=', '-'].includes(event.key)) setView(zoom(view, event.key === '-' ? .8 : 1.25))
    else if (event.key === 'Home') setView(overview())
    else return
    event.preventDefault()
  }

  function focus(index: number) {
    const element = stage.current!
    const p = points[index]
    const x = p.x * view.scale + view.x
    const y = p.y * view.scale + view.y
    if (Math.abs(x) * 2 + nodeWidth * view.scale > element.clientWidth ||
        Math.abs(y) * 2 + nodeHeight * view.scale > element.clientHeight || view.scale < .5) {
      const scale = Math.max(.85, view.scale)
      setView({ scale, x: -p.x * scale, y: -p.y * scale })
    }
  }

  return <div className="board">
    <div className="board-controls">
      <IconButton icon="minus" label="Отдалить" onClick={() => setView(zoom(view, .8))} />
      <span>{Math.round(view.scale * 100)}%</span>
      <IconButton icon="plus" label="Приблизить" onClick={() => setView(zoom(view, 1.25))} />
      <IconButton icon="fit" label="Показать весь граф" onClick={() => setView(overview())} />
      <IconButton icon="retry" label="Восстановить расположение" onClick={arrange} />
    </div>
    <div ref={stage} role="group" tabIndex={0} aria-label="Граф связей. Стрелки перемещают поле, Shift и стрелки — выбранный объект."
      className={'stage' + (moving ? ' moving' : '')}
      onPointerDown={panStart} onPointerMove={panMove} onPointerUp={end} onPointerCancel={end}
      onLostPointerCapture={end} onKeyDown={keyboard}
      style={{ backgroundPosition: view.x + 'px ' + view.y + 'px', backgroundSize: 24 * Math.max(.5, view.scale) + 'px ' + 24 * Math.max(.5, view.scale) + 'px' }}>
      <div className="plane" style={{ transform: 'translate(' + view.x + 'px,' + view.y + 'px) scale(' + view.scale + ')' }}>
        <svg width="1" height="1" aria-hidden="true" className="wires">
          <defs><marker id="arrow" viewBox="0 0 10 10" refX="10" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
            <path d="M0 0 10 5 0 10z" fill="var(--accent)" />
          </marker></defs>
          {membership && points.slice(1).map((p, i) =>
            <line key={i} className="belonging" {...clipLine(points[0], p)} />)}
          {graph.relationships.map((edge, i) => <path d={paths[i]}
            key={edge.id} className={matches(edge, active.ref) ? 'highlight' : ''} markerEnd="url(#arrow)" />)}
        </svg>
        {graph.nodes.map((node, index) => <button key={key(node.ref)} data-index={index} type="button"
          className={'node ' + node.ref.type} style={{
            width: nodeWidth, height: nodeHeight, left: points[index].x, top: points[index].y,
          }} aria-pressed={node === active} title={node.label}
          onClick={event => {
            if (dragged.current && event.detail) return
            select(node)
            focus(index)
          }}
          onFocus={event => { if (event.target.matches(':focus-visible')) focus(index) }}>
          <Icon name={icons[node.ref.type]} size={20} />
          <span><small>{nodeTypes[node.ref.type]}</small><b>{node.label}</b></span>
        </button>)}
      </div>
    </div>
  </div>
}
