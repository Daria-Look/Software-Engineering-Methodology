import type { Edge, NodeRef, Subject } from '../model'
import { nodeTypes } from '../model'

export const nodeWidth = 196
export const nodeHeight = 72
export type Point = { x: number; y: number }
export type Camera = Point & { scale: number }

export function key(ref: NodeRef) {
  return ref.type + ':' + ref.id
}

export function nameOf(subjects: Subject[]) {
  const names = new Map(subjects.map(subject => [key(subject.ref), subject.label]))
  return (ref: NodeRef) => names.get(key(ref)) || nodeTypes[ref.type] + ' № ' + ref.id
}

export function matches(edge: Edge, ref: NodeRef) {
  return key(edge.source) === key(ref) || key(edge.target) === key(ref)
}

function rows(count: number, columns: number, direction: number): Point[] {
  return Array.from({ length: count }, (_, index) => {
    const column = index % columns
    const single = index === count - 1 && count % columns === 1
    const x = single ? 0 : (column % 2 ? 1 : -1) * (116 + 232 * Math.floor(column / 2))
    return { x, y: direction * (1 + Math.floor(index / columns)) * 102 }
  })
}

export function layout(count: number, portrait = false): Point[] {
  if (!count) return []
  const points: Point[] = [{ x: 0, y: 0 }]
  if (portrait) {
    const above = Math.floor(count / 2)
    const columns = 2 * Math.max(1, Math.round(Math.sqrt(count / 12)))
    return [...points, ...rows(above, columns, -1), ...rows(count - 1 - above, columns, 1)]
  }

  if (count <= 11) {
    for (let i = 0; i < count - 1; i++) {
      const angle = 2 * Math.PI * i / (count - 1)
      points.push({ x: Math.round(410 * Math.sin(angle)), y: Math.round(-158 * Math.cos(angle)) })
    }
    return points
  }

  if (count <= 15) {
    const row = [-2, -1, 0, 1, 2]
    points.push(...row.map(column => ({ x: column * 226, y: -138 })))
    const middle = count - 11
    for (let i = 0; i < middle; i++) {
      const direction = i % 2 === 0 ? 1 : -1
      points.push({ x: direction * (2 - Math.floor(i / 2)) * 226, y: 0 })
    }
    points.push(...row.reverse().map(column => ({ x: column * 226, y: 138 })))
    return points
  }

  for (let r = 1; points.length < count; r++) {
    const ring: Point[] = []
    for (let n = -r; n < r; n++) ring.push({ x: n, y: -r })
    for (let n = -r; n < r; n++) ring.push({ x: r, y: n })
    for (let n = r; n > -r; n--) ring.push({ x: n, y: r })
    for (let n = r; n > -r; n--) ring.push({ x: -r, y: n })
    const size = Math.min(ring.length, count - points.length)
    for (let i = 0; i < size; i++) {
      const p = ring[Math.floor(ring.length * i / size)]
      points.push({ x: p.x * 249, y: p.y * 115 })
    }
  }
  return points
}

export function fit(points: Point[], width: number, height: number): Camera {
  const xs = points.map(p => p.x)
  const ys = points.map(p => p.y)
  const left = Math.min(...xs)
  const top = Math.min(...ys)
  const right = Math.max(...xs)
  const bottom = Math.max(...ys)
  const margin = width < 610 ? 38 : 48
  const scale = Math.max(.06, Math.min(1, (width - margin) / (right - left + nodeWidth),
    (height - margin) / (bottom - top + nodeHeight)))
  return { scale, x: -scale * (right + left) / 2, y: -scale * (bottom + top) / 2 }
}

export function initialView(points: Point[], width: number, height: number): Camera {
  const all = fit(points, width, height)
  const readable = width < 610 ? Math.max(.63, Math.min(.85, (width - 38) / (nodeWidth + 232))) : .85
  return all.scale >= readable ? all : { scale: readable, x: 0, y: 0 }
}

export function zoom(view: Camera, factor: number, at: Point = { x: 0, y: 0 }) {
  const scale = Math.min(Math.max(view.scale * factor, 0.06), 2)
  return { scale, x: at.x - (at.x - view.x) * scale / view.scale, y: at.y - (at.y - view.y) * scale / view.scale }
}

export function clipLine(a: Point, b: Point, max = .5) {
  const dx = b.x - a.x
  const dy = b.y - a.y
  const factor = Math.min((nodeWidth / 2 + 5) / Math.abs(dx), (nodeHeight / 2 + 5) / Math.abs(dy), max)
  return { x1: a.x + dx * factor, y1: a.y + dy * factor, x2: b.x - dx * factor, y2: b.y - dy * factor }
}

function crossesCard(a: Point, b: Point, card: Point) {
  let low = 0
  let high = 1
  for (const axis of ['x', 'y'] as const) {
    const margin = (axis === 'x' ? nodeWidth : nodeHeight) / 2 + 3
    const offset = card[axis] - a[axis]
    const delta = b[axis] - a[axis]
    if (!delta) {
      if (Math.abs(offset) > margin) return false
    } else {
      const from = (offset - margin) / delta
      const to = (offset + margin) / delta
      low = Math.max(low, Math.min(from, to))
      high = Math.min(high, Math.max(from, to))
      if (low > high) return false
    }
  }
  return true
}

export function wire(a: Point, b: Point, points: Point[]) {
  const clear = (start: Point, end: Point) =>
    !points.some(p => p !== a && p !== b && crossesCard(start, end, p))
  const { x1, y1, x2, y2 } = clipLine(a, b)
  const direct = 'M' + x1 + ' ' + y1 + 'L' + x2 + ' ' + y2
  if (clear(a, b)) return direct

  const horizontal = [a.y, b.y].flatMap(y => [y - 53, y + 53])
  const vertical = [a.x, b.x].flatMap(x => [x - 112, x + 112])
  const portX = b.x + (a.y === b.y ? 0 : Math.sign(a.x - b.x) * 52)
  const portY = b.y + (a.x === b.x ? 0 : Math.sign(a.y - b.y) * 20)
  const routes = [
    ...horizontal.map(y => [{ x: a.x, y }, { x: portX, y }]),
    ...vertical.map(x => [{ x, y: a.y }, { x, y: portY }]),
  ]
  for (const y of horizontal.slice(0, 2)) {
    for (const x of vertical.slice(2)) routes.push([{ x: a.x, y }, { x, y }, { x, y: portY }])
  }
  for (const turn of routes) {
    const end = turn[turn.length - 1]
    const destination = end.x === portX ? { x: portX, y: b.y } : { x: b.x, y: portY }
    const path = [a, ...turn, destination]
    if (!path.slice(1).every((p, i) => clear(path[i], p))) continue
    const first = clipLine(a, turn[0], 1)
    const last = clipLine(end, destination, 1)
    return 'M' + first.x1 + ' ' + first.y1 + turn.map(t => 'L' + t.x + ' ' + t.y).join('') +
      'L' + last.x2 + ' ' + last.y2
  }
  return direct
}
